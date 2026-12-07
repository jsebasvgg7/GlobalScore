import { createHmac, timingSafeEqual } from "node:crypto";
import { Buffer } from "node:buffer";

export type BoldConfig = {
  environment: "test" | "prod";
  identityKey: string;
  secretKey: string;
  merchantId: string;
  redirect: string;
  nativeRedirect?: string;
  plans: { id: string; amount_in_cents: number; currency: string }[];
};

export type BoldOrder = {
  reference: string;
  amount_in_cents: number;
  currency: string;
  environment: string;
  plan: string;
  checkout_expires_at: string;
  provider_link_id: string | null;
  checkout_client?: "web" | "native";
};

export type BoldLink = {
  id: string;
  reference: string;
  amount_in_cents: number;
  transaction_id: string | null;
  status: "PENDING" | "APPROVED" | "DECLINED" | "VOIDED" | "ERROR";
  provider_status: string;
  environment: "test" | "prod";
};

export const uuidPattern =
  /^[a-f\d]{8}-[a-f\d]{4}-[a-f\d]{4}-[a-f\d]{4}-[a-f\d]{12}$/i;
export const linkPattern = /^LNK_[A-Za-z0-9_-]{1,150}$/;
const apiBase = "https://integrations.api.bold.co/online/link/v1";

type ProviderStage = "create_link" | "lookup_link";
type ProviderFailure =
  | "network_error"
  | "http_error"
  | "invalid_json"
  | "invalid_response"
  | "unexpected_checkout_url"
  | "order_mismatch"
  | "invalid_status"
  | "invalid_transaction_id"
  | "missing_transaction_id";

type ProviderValidation = {
  fields: string[];
  categories: string[];
  terms?: string[];
};

function providerValidation(value: unknown): ProviderValidation | undefined {
  const parts: string[] = [];
  function collect(item: unknown, depth: number) {
    if (depth > 8 || parts.length >= 200) return;
    if (typeof item === "string") parts.push(item.slice(0, 1024));
    else if (Array.isArray(item)) {
      for (const entry of item.slice(0, 10)) collect(entry, depth + 1);
    } else if (isRecord(item)) {
      for (const [key, entry] of Object.entries(item).slice(0, 20)) {
        parts.push(key);
        collect(entry, depth + 1);
      }
    }
  }
  collect(value, 0);
  const text = parts.join(" ").toLowerCase();
  const fields = [
    "amount_type",
    "amount",
    "total_amount",
    "currency",
    "tip_amount",
    "reference",
    "description",
    "expiration_date",
    "callback_url",
    "payment_methods",
    "payer_email",
    "image_url",
    "authorization",
  ].filter((field) => new RegExp(`\\b${field}\\b`).test(text));
  const categories = [
    ["required", /required|missing|requerid|obligatori/],
    ["invalid_value", /invalid|not valid|validation|inválid/],
    ["invalid_type", /integer|float|string|type_error|type error/],
    [
      "out_of_range",
      /greater than|less than|maximum|minimum|out of range|too (large|small|long|short)/,
    ],
    ["expired", /expired|in the past|vencid|expirad/],
    [
      "unsupported",
      /not supported|unsupported|not enabled|not allowed|no soportad/,
    ],
    ["credentials", /api.?key|credential|unauthoriz|forbidden/],
    ["sandbox", /sandbox|test mode|test key|pruebas/],
    [
      "duplicate",
      /duplicate|already|exists|existente|ya existe|duplicad|repetid|previously used|previamente|utilizad|usada|usado|unique|únic|unic|reused/,
    ],
    [
      "invalid_format",
      /format|pattern|alphanumeric|alfanum|character|caracter|length|longitud|hyphen|guion|shorter|longer|letters|numbers/,
    ],
  ].filter(([, pattern]) => (pattern as RegExp).test(text))
    .map(([category]) => category as string);
  const vocabulary = new Set([
    "must",
    "not",
    "cannot",
    "only",
    "contain",
    "start",
    "end",
    "unique",
    "used",
    "exists",
    "duplicate",
    "empty",
    "blank",
    "reference",
    "required",
    "invalid",
    "valid",
    "unknown",
    "unrecognized",
    "unavailable",
    "reserved",
    "length",
    "maximum",
    "minimum",
    "characters",
    "alphanumeric",
    "letters",
    "numbers",
    "integer",
    "string",
    "format",
    "pattern",
    "limit",
    "exceeded",
    "expected",
    "registered",
    "created",
    "already",
    "payment",
    "order",
    "debe",
    "no",
    "puede",
    "solo",
    "contener",
    "iniciar",
    "terminar",
    "unica",
    "única",
    "usada",
    "existe",
    "duplicada",
    "vacia",
    "vacía",
    "referencia",
    "requerida",
    "invalida",
    "inválida",
    "desconocida",
    "disponible",
    "reservada",
    "longitud",
    "maximo",
    "máximo",
    "minimo",
    "mínimo",
    "caracteres",
    "alfanumerica",
    "alfanumérica",
    "letras",
    "numeros",
    "números",
    "formato",
    "registrada",
    "creada",
    "pedido",
  ]);
  const terms = categories.length ? [] : [
    ...new Set(
      text.split(/[^a-záéíóúñ]+/).filter((term) => vocabulary.has(term)),
    ),
  ].slice(0, 30);
  return fields.length || categories.length
    ? { fields, categories, ...(terms.length ? { terms } : {}) }
    : undefined;
}

class BoldProviderError extends Error {
  constructor(
    readonly stage: ProviderStage,
    readonly reason: ProviderFailure,
    readonly httpStatus: number | null = null,
    readonly validation?: ProviderValidation,
  ) {
    super("Bold provider failure");
  }
}

export function paymentDiagnostic(error: unknown): {
  stage: string;
  reason: string;
  http_status?: number | null;
  validation?: ProviderValidation;
} {
  if (error instanceof BoldProviderError) {
    return {
      stage: error.stage,
      reason: error.reason,
      http_status: error.httpStatus,
      ...(error.validation ? { validation: error.validation } : {}),
    };
  }
  return { stage: "handler", reason: "unexpected_error" };
}

async function providerResponse(
  stage: ProviderStage,
  url: string,
  options: RequestInit,
): Promise<unknown> {
  let response: Response;
  try {
    response = await fetch(url, options);
  } catch {
    throw new BoldProviderError(stage, "network_error");
  }
  if (!response.ok) {
    let validation: ProviderValidation | undefined;
    try {
      validation = providerValidation(await response.json());
    } catch {
      validation = undefined;
    }
    throw new BoldProviderError(
      stage,
      "http_error",
      response.status,
      validation,
    );
  }
  try {
    return await response.json();
  } catch {
    throw new BoldProviderError(stage, "invalid_json", response.status);
  }
}

export function isRecord(value: unknown): value is Record<string, unknown> {
  return value !== null && typeof value === "object" && !Array.isArray(value);
}

export function paymentConfig(): BoldConfig {
  const environment = Deno.env.get("BOLD_ENVIRONMENT") || "test";
  if (environment !== "test" && environment !== "prod") {
    throw new Error("Invalid Bold environment");
  }
  if (
    environment === "prod" && Deno.env.get("BOLD_PRODUCTION_ENABLED") !== "true"
  ) throw new Error("Production disabled");
  const identityKey = Deno.env.get("BOLD_IDENTITY_KEY")?.trim() || "";
  const secretKey = Deno.env.get("BOLD_SECRET_KEY")?.trim() || "";
  const merchantId = Deno.env.get("BOLD_MERCHANT_ID")?.trim() || "";
  if (
    !identityKey || !secretKey || !/^[A-Za-z0-9_-]+$/.test(merchantId) ||
    /\s/.test(identityKey)
  ) {
    throw new Error("Missing Bold credentials");
  }
  const redirect = new URL(Deno.env.get("BOLD_REDIRECT_URL") || "");
  if (
    redirect.protocol !== "https:" || redirect.username || redirect.password ||
    redirect.hash || redirect.search
  ) {
    throw new Error("Invalid payment redirect");
  }
  const nativeRedirectValue = Deno.env.get("BOLD_NATIVE_REDIRECT_URL")?.trim();
  const nativeRedirect = nativeRedirectValue
    ? new URL(nativeRedirectValue)
    : null;
  if (
    nativeRedirect && (
      nativeRedirect.protocol !== "https:" || nativeRedirect.username ||
      nativeRedirect.password || nativeRedirect.search || nativeRedirect.hash ||
      nativeRedirect.origin !== redirect.origin
    )
  ) throw new Error("Invalid native payment redirect");
  const plans = ["monthly", "annual"].map((id) => {
    const amount = Number(
      Deno.env.get(`BOLD_${id.toUpperCase()}_AMOUNT_IN_CENTS`) ||
        (id === "monthly" ? "1999900" : "23999900"),
    );
    if (
      !Number.isSafeInteger(amount) || amount < 100000 || amount > 1000000000 ||
      amount % 100 !== 0
    ) {
      throw new Error("Invalid COP price");
    }
    return { id, amount_in_cents: amount, currency: "COP" };
  });
  return {
    environment,
    identityKey,
    secretKey,
    merchantId,
    redirect: redirect.toString(),
    ...(nativeRedirect ? { nativeRedirect: nativeRedirect.toString() } : {}),
    plans,
  };
}

export function checkoutUrl(linkId: string): string {
  if (!linkPattern.test(linkId)) throw new Error("Invalid Bold link ID");
  return `https://checkout.bold.co/payment/${linkId}`;
}

export function validCheckoutUrl(value: unknown, linkId: string): boolean {
  if (!linkPattern.test(linkId) || typeof value !== "string") return false;
  return value === checkoutUrl(linkId) ||
    value === `https://checkout.bold.co/${linkId}`;
}

export async function createPaymentLink(
  order: BoldOrder,
  config: BoldConfig,
): Promise<string> {
  const returnUrl = order.checkout_client === "native"
    ? config.nativeRedirect
    : config.redirect;
  if (!returnUrl) throw new Error("Missing native payment redirect");
  const redirect = new URL(returnUrl);
  redirect.searchParams.set("payment_reference", order.reference);
  const result = await providerResponse("create_link", apiBase, {
    method: "POST",
    headers: {
      Authorization: `x-api-key ${config.identityKey}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      amount_type: "CLOSE",
      amount: {
        currency: "COP",
        total_amount: order.amount_in_cents / 100,
        tip_amount: 0,
      },
      reference: order.reference,
      description: `GlobalScore Plus - ${
        order.plan === "annual" ? "12 meses" : "1 mes"
      }`,
      expiration_date: Date.parse(order.checkout_expires_at) * 1e6,
      callback_url: redirect.toString(),
    }),
    signal: AbortSignal.timeout(15000),
  });
  if (
    !isRecord(result) || !isRecord(result.payload) ||
    typeof result.payload.payment_link !== "string"
  ) {
    throw new BoldProviderError("create_link", "invalid_response");
  }
  const id = result.payload.payment_link;
  if (!validCheckoutUrl(result.payload.url, id)) {
    throw new BoldProviderError("create_link", "unexpected_checkout_url");
  }
  return id;
}

export function parsePaymentLink(data: unknown, order: BoldOrder): BoldLink {
  if (
    !isRecord(data) || data.id !== order.provider_link_id ||
    data.reference !== order.reference ||
    data.amount_type !== "CLOSE" || typeof data.is_sandbox !== "boolean" ||
    data.is_sandbox !== (order.environment === "test") ||
    typeof data.total !== "number" || !Number.isSafeInteger(data.total * 100) ||
    data.total * 100 !== order.amount_in_cents || order.currency !== "COP" ||
    (data.currency !== undefined && data.currency !== "COP")
  ) throw new BoldProviderError("lookup_link", "order_mismatch");
  const statuses: Record<string, BoldLink["status"]> = {
    ACTIVE: "PENDING",
    PROCESSING: "PENDING",
    PAID: "APPROVED",
    REJECTED: "DECLINED",
    CANCELLED: "VOIDED",
    EXPIRED: "ERROR",
  };
  if (
    typeof data.status !== "string" || !Object.hasOwn(statuses, data.status)
  ) throw new BoldProviderError("lookup_link", "invalid_status");
  const transactionId = data.transaction_id ?? null;
  if (
    transactionId !== null &&
    (typeof transactionId !== "string" ||
      !/^[A-Za-z0-9_-]{1,200}$/.test(transactionId))
  ) {
    throw new BoldProviderError("lookup_link", "invalid_transaction_id");
  }
  if (data.status === "PAID" && transactionId === null) {
    throw new BoldProviderError("lookup_link", "missing_transaction_id");
  }
  return {
    id: String(data.id),
    reference: order.reference,
    amount_in_cents: order.amount_in_cents,
    transaction_id: transactionId as string | null,
    status: statuses[data.status],
    provider_status: data.status,
    environment: data.is_sandbox ? "test" : "prod",
  };
}

export async function getPaymentLink(
  order: BoldOrder,
  config: BoldConfig,
): Promise<BoldLink> {
  if (
    !order.provider_link_id || !linkPattern.test(order.provider_link_id) ||
    order.environment !== config.environment
  ) {
    throw new Error("Invalid Bold order");
  }
  const result = await providerResponse(
    "lookup_link",
    `${apiBase}/${order.provider_link_id}`,
    {
      headers: { Authorization: `x-api-key ${config.identityKey}` },
      signal: AbortSignal.timeout(10000),
    },
  );
  return parsePaymentLink(result, order);
}

export function validWebhookSignature(
  body: Uint8Array,
  signature: string | null,
  config: BoldConfig,
): boolean {
  if (!signature || !/^[a-f\d]{64}$/i.test(signature)) return false;
  const expected = createHmac(
    "sha256",
    config.environment === "test" ? "" : config.secretKey,
  )
    .update(Buffer.from(body).toString("base64")).digest();
  return timingSafeEqual(expected, Buffer.from(signature, "hex"));
}

export function transactionArguments(link: BoldLink) {
  return {
    p_reference: link.reference,
    p_link_id: link.id,
    p_transaction_id: link.transaction_id,
    p_amount: link.amount_in_cents,
    p_currency: "COP",
    p_environment: link.environment,
    p_status: link.status,
  };
}
