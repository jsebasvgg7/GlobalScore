import { createClient } from "npm:@supabase/supabase-js@2.86.0";
import { createHmac } from "node:crypto";
import { Buffer } from "node:buffer";
import {
  type BoldConfig,
  checkoutUrl,
  createPaymentLink,
  getPaymentLink,
  parsePaymentLink,
  paymentConfig,
  paymentDiagnostic,
  validCheckoutUrl,
  validWebhookSignature,
} from "../functions/_shared/bold.ts";
import {
  createCheckoutHandler,
  createWebhookHandler,
} from "../functions/_shared/bold-handlers.ts";

function assert(value: unknown, message = "Assertion failed"): asserts value {
  if (!value) throw new Error(message);
}

const owner = "00000000-0000-0000-0000-000000000001";
const reference = "10000000-0000-0000-0000-000000000001";
const config: BoldConfig = {
  environment: "test",
  identityKey: "fixture-identity",
  secretKey: "fixture-secret",
  merchantId: "MERCHANT_TEST",
  redirect: "https://example.com/plus",
  nativeRedirect: "https://example.com/native/index.html",
  plans: [{ id: "monthly", amount_in_cents: 1999900, currency: "COP" }],
};
const order = {
  reference,
  auth_user_id: owner,
  amount_in_cents: 1999900,
  currency: "COP",
  environment: "test",
  plan: "monthly",
  checkout_expires_at: new Date(Date.now() + 1800000).toISOString(),
  provider_link_id: "LNK_test123",
  transaction_id: null as string | null,
  fulfilled_at: null as string | null,
  last_checked_at: null as string | null,
  status: "PENDING",
  provider: "bold",
};
const providerLink = {
  id: order.provider_link_id,
  reference,
  amount_type: "CLOSE",
  is_sandbox: true,
  total: 19999,
  transaction_id: "TX_123",
  status: "PAID",
};

function signedEvent(
  environment: "test" | "prod",
  data: object,
  type = "SALE_APPROVED",
) {
  const body = JSON.stringify({
    type,
    data: {
      merchant_id: config.merchantId,
      payment_id: "TX_123",
      metadata: { reference },
      ...data,
    },
  });
  const signature = createHmac(
    "sha256",
    environment === "test" ? "" : config.secretKey,
  )
    .update(Buffer.from(body).toString("base64")).digest("hex");
  return new Request("https://functions.example/bold-webhook", {
    method: "POST",
    body,
    headers: { "x-bold-signature": signature },
  });
}

function checkoutRequest(body: object) {
  return new Request("https://functions.example/bold-checkout", {
    method: "POST",
    body: JSON.stringify(body),
    headers: { Authorization: "Bearer fixture-user-token" },
  });
}

function fixture(
  settings: {
    environment?: "test" | "prod";
    missing?: boolean;
    creating?: boolean;
    provider?: object;
    savedOrder?: Partial<typeof order>;
    access?: { expires_at: string; revoked: boolean };
  } = {},
) {
  const testConfig = { ...config, environment: settings.environment || "test" };
  let saved = {
    ...order,
    environment: testConfig.environment,
    provider_link_id: settings.creating ? null : order.provider_link_id,
    ...settings.savedOrder,
  };
  const calls: {
    path: string;
    method: string;
    body: Record<string, unknown> | null;
    search: URLSearchParams;
  }[] = [];
  const rpc: Record<string, unknown>[] = [];
  const original = globalThis.fetch;
  const fetcher: typeof fetch = async (input, init) => {
    const url = new URL(input instanceof Request ? input.url : String(input));
    const method = init?.method || "GET";
    const body = typeof init?.body === "string"
      ? await new Response(init.body).json()
      : null;
    calls.push({ path: url.pathname, method, body, search: url.searchParams });
    if (url.hostname === "integrations.api.bold.co") {
      assert(
        new Headers(init?.headers).get("Authorization") ===
          "x-api-key fixture-identity",
      );
      if (method === "POST") {
        return Response.json({
          payload: {
            payment_link: "LNK_test123",
            url: checkoutUrl("LNK_test123"),
          },
          errors: [],
        });
      }
      return Response.json({
        ...providerLink,
        is_sandbox: testConfig.environment === "test",
        ...settings.provider,
      });
    }
    assert(url.hostname === "database.example", "Unexpected network request");
    if (url.pathname === "/auth/v1/user") {
      return Response.json({
        id: owner,
        aud: "authenticated",
        role: "authenticated",
      });
    }
    if (url.pathname === "/rest/v1/plus_access") {
      return Response.json(settings.access ? [settings.access] : []);
    }
    if (url.pathname === "/rest/v1/rpc/apply_bold_transaction") {
      rpc.push(body);
      saved = {
        ...saved,
        status: body.p_status,
        transaction_id: body.p_transaction_id,
        fulfilled_at:
          body.p_status === "APPROVED" && testConfig.environment === "prod"
            ? new Date().toISOString()
            : null,
      };
      return new Response(null, { status: 204 });
    }
    assert(
      url.pathname === "/rest/v1/plus_payment_orders",
      "Unexpected database route",
    );
    if (method === "HEAD") {
      return new Response(null, { headers: { "Content-Range": "*/0" } });
    }
    if (method === "POST") {
      saved = { ...saved, ...body, provider_link_id: null };
    }
    if (method === "PATCH") saved = { ...saved, ...body };
    const notFound = settings.missing ||
      (settings.creating && method === "GET" && url.searchParams.has("status"));
    const object = new Headers(init?.headers).get("Accept")?.includes(
      "vnd.pgrst.object",
    );
    return Response.json(object ? saved : notFound ? [] : [saved]);
  };
  globalThis.fetch = fetcher;
  const db = createClient("https://database.example", "fixture-service-key", {
    auth: { persistSession: false, autoRefreshToken: false },
    global: { fetch: fetcher },
  });
  return {
    db,
    config: testConfig,
    calls,
    rpc,
    restore: () => {
      globalThis.fetch = original;
    },
  };
}

Deno.test("webhook HMAC matches independent UTF-8 fixture and rejects changed bytes", () => {
  const body = new TextEncoder().encode('{"message":"Plus ⚽"}');
  const prod = { ...config, environment: "prod" as const };
  const signature =
    "c44e83a75824d701d347429dc3a8f7e1045c1ac88d41931c041d10a4d3ee84b5";
  const testSignature =
    "6ad5ec9fbeb4d1fbcbef3ff0e7b0fe9240acdf8e4a852dd4835fc629ce38dd45";
  assert(validWebhookSignature(body, signature, prod));
  assert(
    !validWebhookSignature(
      new TextEncoder().encode('{"message":"Plus"}'),
      signature,
      prod,
    ),
  );
  assert(!validWebhookSignature(body, testSignature, prod));
  assert(validWebhookSignature(body, testSignature, config));
  assert(!validWebhookSignature(body, null, prod));
  assert(!validWebhookSignature(body, "bad-signature", prod));
});

Deno.test("provider verification rejects swapped link, owner reference, price, currency and environment", () => {
  assert(parsePaymentLink(providerLink, order).status === "APPROVED");
  for (
    const patch of [
      { id: "LNK_other" },
      { reference: "other" },
      { total: 1999900 },
      { currency: "USD" },
      { is_sandbox: false },
      { amount_type: "OPEN" },
      { status: "unknown" },
      { transaction_id: null },
    ]
  ) {
    let rejected = false;
    try {
      parsePaymentLink({ ...providerLink, ...patch }, order);
    } catch {
      rejected = true;
    }
    assert(rejected, `Accepted ${JSON.stringify(patch)}`);
  }
  assert(
    parsePaymentLink({
      ...providerLink,
      status: "PROCESSING",
      transaction_id: null,
    }, order).status === "PENDING",
  );
});

Deno.test("link creation uses pesos, fixed amount and server-owned reference", async () => {
  const f = fixture();
  try {
    assert(await createPaymentLink(order, config) === "LNK_test123");
    const body = f.calls[0].body!;
    assert((body.amount as Record<string, unknown>).total_amount === 19999);
    assert(body.amount_type === "CLOSE" && body.reference === reference);
    assert(
      new URL(String(body.callback_url)).searchParams.get(
        "payment_reference",
      ) === reference,
    );
    assert(!JSON.stringify(body).includes(config.secretKey));
  } finally {
    f.restore();
  }
});

Deno.test("provider diagnostics identify HTTP failures without exposing response bodies or credentials", async () => {
  const original = globalThis.fetch;
  try {
    for (const status of [401, 403, 429, 500]) {
      globalThis.fetch = () =>
        Promise.resolve(
          new Response(
            `${config.identityKey} ${config.secretKey} private-provider-response`,
            { status },
          ),
        );
      for (
        const [stage, request] of [
          ["create_link", () => createPaymentLink(order, config)],
          ["lookup_link", () => getPaymentLink(order, config)],
        ] as const
      ) {
        let diagnostic;
        try {
          await request();
        } catch (error) {
          diagnostic = paymentDiagnostic(error);
        }
        assert(
          JSON.stringify(diagnostic) === JSON.stringify({
            stage,
            reason: "http_error",
            http_status: status,
          }),
        );
      }
    }
    assert(
      JSON.stringify(paymentDiagnostic(new Error(config.secretKey))) ===
        JSON.stringify({ stage: "handler", reason: "unexpected_error" }),
    );
  } finally {
    globalThis.fetch = original;
  }
});

Deno.test("provider validation diagnostics only expose recognized fields and categories", async () => {
  const original = globalThis.fetch;
  globalThis.fetch = () =>
    Promise.resolve(Response.json({
      errors: [{
        field: "expiration_date",
        message:
          `Invalid integer; maximum exceeded. ${config.secretKey} person@example.com https://private.example/order`,
      }],
      unknown: { identity: config.identityKey },
    }, { status: 400 }));
  try {
    let diagnostic;
    try {
      await createPaymentLink(order, config);
    } catch (error) {
      diagnostic = paymentDiagnostic(error);
    }
    assert(
      JSON.stringify(diagnostic) === JSON.stringify({
        stage: "create_link",
        reason: "http_error",
        http_status: 400,
        validation: {
          fields: ["expiration_date"],
          categories: ["invalid_value", "invalid_type", "out_of_range"],
        },
      }),
    );
  } finally {
    globalThis.fetch = original;
  }
});

Deno.test("provider validation diagnostics omit unrecognized response values", async () => {
  const original = globalThis.fetch;
  globalThis.fetch = () =>
    Promise.resolve(Response.json({
      errors: [{ message: config.secretKey, code: config.identityKey }],
    }, { status: 400 }));
  try {
    let diagnostic;
    try {
      await getPaymentLink(order, config);
    } catch (error) {
      diagnostic = paymentDiagnostic(error);
    }
    assert(
      JSON.stringify(diagnostic) === JSON.stringify({
        stage: "lookup_link",
        reason: "http_error",
        http_status: 400,
      }),
    );
  } finally {
    globalThis.fetch = original;
  }
});

Deno.test("unclassified validation only records a fixed technical vocabulary", async () => {
  const original = globalThis.fetch;
  globalThis.fetch = () =>
    Promise.resolve(Response.json({
      errors: [{
        field: "reference",
        message:
          `Must not start with reserved ${config.secretKey} person@example.com`,
      }],
    }, { status: 400 }));
  try {
    let diagnostic;
    try {
      await createPaymentLink(order, config);
    } catch (error) {
      diagnostic = paymentDiagnostic(error);
    }
    assert(
      JSON.stringify(diagnostic) === JSON.stringify({
        stage: "create_link",
        reason: "http_error",
        http_status: 400,
        validation: {
          fields: ["reference"],
          categories: [],
          terms: ["reference", "must", "not", "start", "reserved"],
        },
      }),
    );
  } finally {
    globalThis.fetch = original;
  }
});

Deno.test("reference diagnostics distinguish duplicate and format rejection in provider messages", async () => {
  const original = globalThis.fetch;
  try {
    for (
      const [message, category] of [
        ["La referencia ya existe", "duplicate"],
        ["Reference must be unique", "duplicate"],
        ["Reference has already been used", "duplicate"],
        ["Reference does not match the expected pattern", "invalid_format"],
      ]
    ) {
      globalThis.fetch = () =>
        Promise.resolve(Response.json({
          errors: [{ field: "reference", message }],
        }, { status: 400 }));
      let diagnostic;
      try {
        await createPaymentLink(order, config);
      } catch (error) {
        diagnostic = paymentDiagnostic(error);
      }
      assert(diagnostic && "validation" in diagnostic);
      assert(diagnostic.validation?.fields[0] === "reference");
      assert(diagnostic.validation?.categories.includes(category));
    }
  } finally {
    globalThis.fetch = original;
  }
});

Deno.test("provider diagnostics distinguish transport, JSON and contract failures", async () => {
  const original = globalThis.fetch;
  try {
    for (
      const [reason, fetcher] of [
        ["network_error", () => Promise.reject(new Error(config.secretKey))],
        ["invalid_json", () => Promise.resolve(new Response(config.secretKey))],
        [
          "invalid_response",
          () => Promise.resolve(Response.json({ private: config.secretKey })),
        ],
      ] as const
    ) {
      globalThis.fetch = fetcher;
      let diagnostic;
      try {
        await createPaymentLink(order, config);
      } catch (error) {
        diagnostic = paymentDiagnostic(error);
      }
      assert(
        diagnostic?.stage === "create_link" && diagnostic.reason === reason,
      );
      assert(!JSON.stringify(diagnostic).includes(config.secretKey));
    }
  } finally {
    globalThis.fetch = original;
  }
});

Deno.test("checkout logs safe provider diagnostics and keeps the client error generic", async () => {
  const f = fixture({ creating: true });
  const fixtureFetch = globalThis.fetch;
  const originalLog = console.error;
  const logs: unknown[][] = [];
  console.error = (...values) => {
    logs.push(values);
  };
  globalThis.fetch = (input, options) => {
    const url = new URL(input instanceof Request ? input.url : String(input));
    return url.hostname === "integrations.api.bold.co"
      ? Promise.resolve(new Response(config.secretKey, { status: 403 }))
      : fixtureFetch(input, options);
  };
  try {
    const response = await createCheckoutHandler(() => f.db, () => f.config)(
      checkoutRequest({ action: "create", plan: "monthly" }),
    );
    const body = await response.text();
    assert(response.status === 502 && f.rpc.length === 0);
    assert(logs.length === 1 && logs[0][0] === "Bold checkout failed");
    assert(
      logs[0][1] === JSON.stringify({
        stage: "create_link",
        reason: "http_error",
        http_status: 403,
      }),
    );
    assert(!body.includes("create_link") && !body.includes(config.secretKey));
    assert(!JSON.stringify(logs).includes(config.identityKey));
    assert(!JSON.stringify(logs).includes(config.secretKey));
  } finally {
    console.error = originalLog;
    f.restore();
  }
});

Deno.test("checkout accepts official payment and legacy paths only for the matching link", async () => {
  const id = "LNK_test123";
  const original = globalThis.fetch;
  try {
    for (
      const url of [
        `https://checkout.bold.co/payment/${id}`,
        `https://checkout.bold.co/${id}`,
      ]
    ) {
      assert(validCheckoutUrl(url, id));
      globalThis.fetch = () =>
        Promise.resolve(Response.json({
          payload: { payment_link: id, url },
        }));
      assert(await createPaymentLink(order, config) === id);
    }
    for (
      const url of [
        `http://checkout.bold.co/payment/${id}`,
        `https://checkout.bold.co.attacker.example/payment/${id}`,
        `https://attacker.example/payment/${id}`,
        `https://checkout.bold.co@attacker.example/payment/${id}`,
        `https://user:password@checkout.bold.co/payment/${id}`,
        `https://checkout.bold.co:444/payment/${id}`,
        "https://checkout.bold.co/payment/LNK_other",
        `https://checkout.bold.co/payment/${id}/`,
        `https://checkout.bold.co/payment/${id}?next=https://attacker.example`,
        `https://checkout.bold.co/payment/${id}#fragment`,
        `https://checkout.bold.co/payment/%4cNK_test123`,
        `https://checkout.bold.co/another/${id}`,
      ]
    ) {
      assert(!validCheckoutUrl(url, id));
      globalThis.fetch = () =>
        Promise.resolve(Response.json({
          payload: { payment_link: id, url },
        }));
      let rejected = false;
      try {
        await createPaymentLink(order, config);
      } catch (error) {
        rejected =
          paymentDiagnostic(error).reason === "unexpected_checkout_url";
      }
      assert(rejected);
    }
    assert(!validCheckoutUrl(null, id));
    assert(
      !validCheckoutUrl("https://checkout.bold.co/payment/other", "other"),
    );
    assert(checkoutUrl(id) === `https://checkout.bold.co/payment/${id}`);
  } finally {
    globalThis.fetch = original;
  }
});

Deno.test("native checkout uses its server-controlled return and separates pending orders by client", async () => {
  const f = fixture({
    creating: true,
    provider: { status: "ACTIVE", transaction_id: null },
  });
  try {
    const response = await createCheckoutHandler(() => f.db, () => f.config)(
      checkoutRequest({
        action: "create",
        plan: "monthly",
        checkout_client: "native",
        redirect: "https://attacker.example",
      }),
    );
    assert(response.status === 200);
    const creation = f.calls.find((call) =>
      call.path === "/online/link/v1" && call.method === "POST"
    )!;
    const callback = new URL(String(creation.body!.callback_url));
    assert(
      callback.origin === "https://example.com" &&
        callback.pathname === "/native/index.html",
    );
    assert(callback.searchParams.get("payment_reference") === reference);
    const insertion = f.calls.find((call) =>
      call.path === "/rest/v1/plus_payment_orders" && call.method === "POST"
    )!;
    assert(insertion.body!.checkout_client === "native");
    const pending = f.calls.find((call) =>
      call.path === "/rest/v1/plus_payment_orders" && call.search.has("status")
    )!;
    assert(pending.search.get("checkout_client") === "eq.native");
  } finally {
    f.restore();
  }
});

Deno.test("native status restores only orders for the native client and authenticated owner", async () => {
  const f = fixture();
  try {
    const response = await createCheckoutHandler(() => f.db, () => f.config)(
      checkoutRequest({ action: "status", checkout_client: "native" }),
    );
    assert(response.status === 200);
    const lookup = f.calls.find((call) =>
      call.path === "/rest/v1/plus_payment_orders"
    )!;
    assert(lookup.search.get("checkout_client") === "eq.native");
    assert(lookup.search.get("auth_user_id") === `eq.${owner}`);
    assert(
      lookup.search.get("provider") === "eq.bold" &&
        lookup.search.get("environment") === "eq.test",
    );
  } finally {
    f.restore();
  }
});

Deno.test("checkout rejects unknown clients and missing native return before creating an order", async () => {
  for (const client of ["other", "native"]) {
    const f = fixture();
    try {
      const response = await createCheckoutHandler(
        () => f.db,
        () => ({ ...f.config, nativeRedirect: undefined }),
      )(
        checkoutRequest({
          action: "create",
          plan: "monthly",
          checkout_client: client,
        }),
      );
      assert(response.status === (client === "other" ? 400 : 503));
      assert(
        !f.calls.some((call) => call.path === "/rest/v1/plus_payment_orders"),
      );
    } finally {
      f.restore();
    }
  }
});

Deno.test("link webhooks resolve LNK references and verify the provider before applying payment", async () => {
  for (const missing of [false, true]) {
    const f = fixture({ missing });
    try {
      const response = await createWebhookHandler(() => f.db, () => f.config)(
        signedEvent("test", {
          metadata: { reference: order.provider_link_id },
        }),
      );
      assert(response.status === 200);
      const lookup = f.calls.find((call) =>
        call.path === "/rest/v1/plus_payment_orders"
      )!;
      assert(
        lookup.search.get("provider_link_id") ===
          `eq.${order.provider_link_id}`,
      );
      assert(!lookup.search.has("reference"));
      assert(
        lookup.search.get("provider") === "eq.bold" &&
          lookup.search.get("environment") === "eq.test",
      );
      assert(f.rpc.length === (missing ? 0 : 1));
      if (!missing) {
        assert(
          f.rpc[0].p_reference === reference &&
            f.rpc[0].p_environment === "test",
        );
      }
    } finally {
      f.restore();
    }
  }
});

Deno.test("link webhooks reject malformed references and provider mismatches", async () => {
  const malformed = fixture();
  try {
    const response = await createWebhookHandler(
      () => malformed.db,
      () => malformed.config,
    )(
      signedEvent("test", {
        metadata: { reference: "LNK_bad?reference=other" },
      }),
    );
    assert(response.status === 200 && malformed.calls.length === 0);
  } finally {
    malformed.restore();
  }
  const f = fixture({ provider: { reference: "another-order" } });
  try {
    const response = await createWebhookHandler(() => f.db, () => f.config)(
      signedEvent("test", { metadata: { reference: order.provider_link_id } }),
    );
    assert(response.status === 503 && f.rpc.length === 0);
  } finally {
    f.restore();
  }
});

Deno.test("checkout requires authentication before accessing the database", async () => {
  const handler = createCheckoutHandler(() => {
    throw new Error("Must not access database");
  });
  assert(
    (await handler(
      new Request("https://functions.example", { method: "POST" }),
    )).status === 401,
  );
  assert(
    (await handler(
      new Request("https://functions.example", { method: "OPTIONS" }),
    )).status === 200,
  );
});

Deno.test("status cannot retrieve another account and always filters provider and environment", async () => {
  const f = fixture({ missing: true });
  try {
    const handler = createCheckoutHandler(() => f.db, () => f.config);
    assert(
      (await handler(checkoutRequest({ action: "status", reference })))
        .status === 404,
    );
    const query = f.calls.find((call) =>
      call.path === "/rest/v1/plus_payment_orders"
    )!.search;
    assert(
      query.get("auth_user_id") === `eq.${owner}` &&
        query.get("provider") === "eq.bold" &&
        query.get("environment") === "eq.test",
    );
    assert(f.rpc.length === 0);
    const latest = await handler(checkoutRequest({ action: "status" }));
    assert(latest.status === 200 && (await latest.json()).reference === null);
  } finally {
    f.restore();
  }
});

Deno.test("approved webhook payload cannot grant access while provider reports processing", async () => {
  const f = fixture({
    environment: "prod",
    provider: { status: "PROCESSING" },
  });
  try {
    const handler = createWebhookHandler(() => f.db, () => f.config);
    assert((await handler(signedEvent("prod", {}))).status === 200);
    assert(f.rpc.length === 1 && f.rpc[0].p_status === "PENDING");
  } finally {
    f.restore();
  }
});

Deno.test("approved production payment uses provider amount and reference, ignoring payload values", async () => {
  const f = fixture({ environment: "prod" });
  try {
    const handler = createWebhookHandler(() => f.db, () => f.config);
    assert(
      (await handler(
        signedEvent("prod", { amount: { total: 1, currency: "USD" } }),
      )).status === 200,
    );
    assert(
      f.rpc[0].p_status === "APPROVED" && f.rpc[0].p_amount === 1999900 &&
        f.rpc[0].p_environment === "prod",
    );
    assert(
      f.rpc[0].p_reference === reference &&
        f.rpc[0].p_link_id === order.provider_link_id,
    );
  } finally {
    f.restore();
  }
});

Deno.test("webhook rejects another merchant and invalid signature before database lookup", async () => {
  const handler = createWebhookHandler(() => {
    throw new Error("Must not access database");
  }, () => config);
  assert(
    (await handler(signedEvent("test", { merchant_id: "OTHER" }))).status ===
      401,
  );
  assert(
    (await handler(
      new Request("https://functions.example", { method: "POST", body: "{}" }),
    )).status === 401,
  );
});

Deno.test("sandbox cannot consume a production payment even with a valid sandbox signature", async () => {
  const f = fixture({ provider: { is_sandbox: false } });
  try {
    const handler = createWebhookHandler(() => f.db, () => f.config);
    assert((await handler(signedEvent("test", {}))).status === 503);
    assert(f.rpc.length === 0);
  } finally {
    f.restore();
  }
});

Deno.test("status restores latest payment and verifies it without trusting callback status or transaction", async () => {
  const f = fixture();
  try {
    const handler = createCheckoutHandler(() => f.db, () => f.config);
    const response = await handler(
      checkoutRequest({
        action: "status",
        transaction_id: "forged",
        status: "APPROVED",
      }),
    );
    assert(response.status === 200);
    assert((await response.json()).reference === reference);
    assert(
      f.rpc[0].p_transaction_id === "TX_123" &&
        f.rpc[0].p_environment === "test",
    );
  } finally {
    f.restore();
  }
});

Deno.test("checkout creates an owned order and exposes no secrets or mismatched live checkout", async () => {
  for (const mismatch of [false, true]) {
    const f = fixture({
      creating: true,
      provider: {
        status: "ACTIVE",
        transaction_id: null,
        is_sandbox: !mismatch,
      },
    });
    try {
      const handler = createCheckoutHandler(() => f.db, () => f.config);
      const response = await handler(
        checkoutRequest({
          action: "create",
          plan: "monthly",
          auth_user_id: "forged",
          amount_in_cents: 1,
        }),
      );
      const result = await response.json();
      assert(response.status === (mismatch ? 502 : 200));
      const inserted = f.calls.find((call) =>
        call.method === "POST" && call.path === "/rest/v1/plus_payment_orders"
      )!.body!;
      assert(
        inserted.auth_user_id === owner &&
          inserted.amount_in_cents === 1999900 && inserted.provider === "bold",
      );
      if (mismatch) assert(result.checkout_url === undefined);
      else assert(result.checkout_url === checkoutUrl("LNK_test123"));
      assert(
        !JSON.stringify(result).includes(config.secretKey) &&
          !JSON.stringify(result).includes(config.identityKey),
      );
    } finally {
      f.restore();
    }
  }
});

Deno.test("configuration defaults to sandbox, preserves approved prices and requires explicit production enablement", () => {
  const values: Record<string, string> = {
    BOLD_ENVIRONMENT: "",
    BOLD_PRODUCTION_ENABLED: "false",
    BOLD_IDENTITY_KEY: "fixture-identity",
    BOLD_SECRET_KEY: "fixture-secret",
    BOLD_MERCHANT_ID: "MERCHANT_TEST",
    BOLD_REDIRECT_URL: "https://example.com/plus",
    BOLD_NATIVE_REDIRECT_URL: "https://example.com/native/index.html",
    BOLD_MONTHLY_AMOUNT_IN_CENTS: "",
    BOLD_ANNUAL_AMOUNT_IN_CENTS: "",
  };
  const previous = Object.fromEntries(
    Object.keys(values).map((key) => [key, Deno.env.get(key)]),
  );
  try {
    for (const [key, value] of Object.entries(values)) Deno.env.set(key, value);
    assert(paymentConfig().environment === "test");
    assert(
      paymentConfig().nativeRedirect ===
        "https://example.com/native/index.html",
    );
    assert(
      paymentConfig().plans[0].amount_in_cents === 1999900 &&
        paymentConfig().plans[1].amount_in_cents === 23999900,
    );
    for (
      const [key, value] of [
        ["BOLD_ENVIRONMENT", "prod"],
        [
          "BOLD_REDIRECT_URL",
          "http://example.com/plus",
        ],
        ["BOLD_MONTHLY_AMOUNT_IN_CENTS", "1999901"],
        [
          "BOLD_NATIVE_REDIRECT_URL",
          "https://attacker.example/native/index.html",
        ],
        ["BOLD_NATIVE_REDIRECT_URL", "http://example.com/native/index.html"],
        [
          "BOLD_NATIVE_REDIRECT_URL",
          "https://example.com/native/index.html?next=other",
        ],
      ]
    ) {
      Deno.env.set(key, value);
      let rejected = false;
      try {
        paymentConfig();
      } catch {
        rejected = true;
      }
      assert(rejected);
      Deno.env.set(key, values[key]);
    }
  } finally {
    for (const [key, value] of Object.entries(previous)) {
      if (value === undefined) Deno.env.delete(key);
      else Deno.env.set(key, value);
    }
  }
});

Deno.test("void webhook applies only the independently verified provider state", async () => {
  for (const status of ["PAID", "CANCELLED"]) {
    const f = fixture({
      provider: {
        status,
        transaction_id: status === "CANCELLED" ? null : "TX_123",
      },
    });
    try {
      const response = await createWebhookHandler(() => f.db, () => f.config)(
        signedEvent("test", { metadata: { reference } }, "VOID_APPROVED"),
      );
      assert(response.status === 200 && f.rpc.length === 1);
      assert(f.rpc[0].p_status === (status === "PAID" ? "APPROVED" : "VOIDED"));
      assert(
        f.rpc[0].p_transaction_id === (status === "PAID" ? "TX_123" : null),
      );
    } finally {
      f.restore();
    }
  }
});

Deno.test("signed production void overrides a paid link only for the bound transaction", async () => {
  for (const status of ["PAID", "CANCELLED"]) {
    const f = fixture({
      environment: "prod",
      savedOrder: { status: "APPROVED", transaction_id: "TX_123", fulfilled_at: "2026-12-07T12:00:00Z" },
      provider: { status, transaction_id: status === "PAID" ? "TX_123" : null },
    });
    try {
      const response = await createWebhookHandler(() => f.db, () => f.config)(
        signedEvent("prod", { amount: { currency: "COP", total: 19999 } }, "VOID_APPROVED"),
      );
      assert(response.status === 200 && f.rpc.length === 1);
      assert(f.rpc[0].p_status === "VOIDED" && f.rpc[0].p_transaction_id === "TX_123");
      assert(f.calls.some((call) => call.path.endsWith("/LNK_test123") && call.method === "GET"));
    } finally { f.restore(); }
  }
});

Deno.test("production void rejects mismatched signed event data without applying SQL", async () => {
  for (const data of [
    { payment_id: "TX_other" },
    { payment_id: null },
    { amount: { currency: "USD", total: 19999 } },
    { amount: { currency: "COP", total: 1 } },
    { amount: { currency: "COP", total: "19999" } },
    { amount: null },
    { merchant_id: "OTHER" },
  ]) {
    const f = fixture({ environment: "prod", savedOrder: { status: "APPROVED", transaction_id: "TX_123" } });
    try {
      const response = await createWebhookHandler(() => f.db, () => f.config)(
        signedEvent("prod", { amount: { currency: "COP", total: 19999 }, ...data }, "VOID_APPROVED"),
      );
      assert([400, 401].includes(response.status) && f.rpc.length === 0);
    } finally { f.restore(); }
  }
});

Deno.test("production void rejects provider mismatches and inconclusive states", async () => {
  for (const provider of [
    { transaction_id: "TX_other" },
    { reference: "other" },
    { id: "LNK_other" },
    { total: 1 },
    { currency: "USD" },
    { is_sandbox: true },
    { status: "PROCESSING" },
    { status: "EXPIRED" },
  ]) {
    const f = fixture({ environment: "prod", savedOrder: { transaction_id: "TX_123" }, provider });
    try {
      const response = await createWebhookHandler(() => f.db, () => f.config)(
        signedEvent("prod", { amount: { currency: "COP", total: 19999 } }, "VOID_APPROVED"),
      );
      assert([409, 503].includes(response.status) && f.rpc.length === 0);
    } finally { f.restore(); }
  }
});

Deno.test("production void rejects sandbox signature and forwards duplicates and late approvals to SQL", async () => {
  const f = fixture({ environment: "prod", savedOrder: { transaction_id: "TX_123", status: "APPROVED" } });
  const handler = createWebhookHandler(() => f.db, () => f.config);
  const data = { amount: { currency: "COP", total: 19999 } };
  try {
    assert((await handler(signedEvent("test", data, "VOID_APPROVED"))).status === 401);
    assert(f.rpc.length === 0);
    for (let i = 0; i < 2; i++) {
      assert((await handler(signedEvent("prod", data, "VOID_APPROVED"))).status === 200);
    }
    assert(f.rpc.every((call) => call.p_status === "VOIDED"));
    assert((await handler(signedEvent("prod", {}, "SALE_APPROVED"))).status === 200);
    assert(f.rpc.at(-1)?.p_status === "APPROVED");
  } finally { f.restore(); }
});

Deno.test("checkout blocks active Plus for web and native without creating orders or provider links", async () => {
  for (const checkout_client of ["web", "native"]) {
    for (
      const expires_at of [
        new Date(Date.now() + 86400000).toISOString(),
        "9999-12-31T00:00:00Z",
      ]
    ) {
      const f = fixture({
        creating: true,
        environment: "prod",
        access: { expires_at, revoked: false },
      });
      try {
        const response = await createCheckoutHandler(
          () => f.db,
          () => f.config,
        )(checkoutRequest({
          action: "create",
          plan: "monthly",
          checkout_client,
        }));
        assert(response.status === 409);
        assert((await response.json()).error.includes("Plus activo"));
        assert(
          !f.calls.some((call) => call.path === "/rest/v1/plus_payment_orders"),
        );
        assert(!f.calls.some((call) => call.path.startsWith("/online/")));
      } finally {
        f.restore();
      }
    }
  }
});

Deno.test("checkout allows expired or revoked Plus to purchase again", async () => {
  for (
    const access of [
      { expires_at: new Date(Date.now() - 1000).toISOString(), revoked: false },
      {
        expires_at: new Date(Date.now() + 86400000).toISOString(),
        revoked: true,
      },
    ]
  ) {
    const f = fixture({
      creating: true,
      environment: "prod",
      access,
      provider: { status: "ACTIVE", transaction_id: null },
    });
    try {
      const response = await createCheckoutHandler(() => f.db, () => f.config)(
        checkoutRequest({ action: "create", plan: "monthly" }),
      );
      assert(response.status === 200);
      assert(
        f.calls.some((call) =>
          call.path === "/online/link/v1" && call.method === "POST"
        ),
      );
    } finally {
      f.restore();
    }
  }
});
