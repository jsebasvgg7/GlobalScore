import type { SupabaseClient } from "npm:@supabase/supabase-js@2.86.0";
import {
  type BoldConfig,
  type BoldOrder,
  checkoutUrl,
  createPaymentLink,
  getPaymentLink,
  isRecord,
  linkPattern,
  paymentConfig,
  paymentDiagnostic,
  transactionArguments,
  uuidPattern,
  validWebhookSignature,
} from "./bold.ts";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers":
    "authorization, apikey, x-client-info, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const reply = (status: number, data: object) =>
  Response.json(data, { status, headers: cors });
type DatabaseFactory = () => SupabaseClient;
type ConfigFactory = () => BoldConfig;
type PaymentOrder = BoldOrder & {
  transaction_id: string | null;
  fulfilled_at: string | null;
  status: string;
  last_checked_at: string | null;
};

async function refreshPayment(
  db: SupabaseClient,
  order: PaymentOrder,
  config: BoldConfig,
) {
  const link = await getPaymentLink(order, config);
  const { error } = await db.rpc(
    "apply_bold_transaction",
    transactionArguments(link),
  );
  if (error) throw error;
  return link;
}

export function createCheckoutHandler(
  database: DatabaseFactory,
  configuration: ConfigFactory = paymentConfig,
) {
  return async (request: Request): Promise<Response> => {
    if (request.method === "OPTIONS") {
      return new Response(null, { headers: cors });
    }
    if (request.method !== "POST") {
      return reply(405, { error: "Método no permitido." });
    }
    const token = request.headers.get("authorization")?.match(
      /^Bearer\s+(\S+)$/i,
    )?.[1];
    if (!token) return reply(401, { error: "Inicia sesión para continuar." });
    try {
      const db = database();
      const { data: { user }, error: authError } = await db.auth.getUser(token);
      if (authError || !user) {
        return reply(401, { error: "Tu sesión ha caducado." });
      }
      let body: unknown;
      try {
        body = await request.json();
      } catch {
        return reply(400, { error: "Solicitud inválida." });
      }
      if (!isRecord(body)) return reply(400, { error: "Solicitud inválida." });
      const checkoutClient = body.checkout_client ?? "web";
      if (checkoutClient !== "web" && checkoutClient !== "native") {
        return reply(400, { error: "Cliente de pago inválido." });
      }
      let config: BoldConfig;
      try {
        config = configuration();
      } catch {
        return reply(503, { error: "Los pagos todavía no están disponibles." });
      }
      if (body.action === "plans") {
        return reply(200, {
          plans: config.plans,
          environment: config.environment,
        });
      }
      if (body.action === "status") {
        if (
          body.reference != null &&
          (typeof body.reference !== "string" ||
            !uuidPattern.test(body.reference))
        ) return reply(400, { error: "Referencia inválida." });
        let query = db.from("plus_payment_orders").select("*")
          .eq("auth_user_id", user.id).eq("provider", "bold")
          .eq("checkout_client", checkoutClient).eq(
            "environment",
            config.environment,
          );
        query = typeof body.reference === "string"
          ? query.eq("reference", body.reference)
          : query.gte(
            "created_at",
            new Date(Date.now() - 86400000).toISOString(),
          ).order("created_at", { ascending: false }).limit(1);
        const { data: order, error } = await query.maybeSingle();
        if (error) throw error;
        if (!order) {
          return body.reference
            ? reply(404, { error: "Pago no encontrado." })
            : reply(200, { reference: null });
        }
        if (
          order.provider_link_id && !order.fulfilled_at &&
          order.status !== "APPROVED" &&
          (!order.last_checked_at ||
            Date.parse(order.last_checked_at) < Date.now() - 15000)
        ) {
          const { data: lease, error: leaseError } = await db.from(
            "plus_payment_orders",
          )
            .update({ last_checked_at: new Date().toISOString() }).eq(
              "reference",
              order.reference,
            )
            .or(
              `last_checked_at.is.null,last_checked_at.lt.${
                new Date(Date.now() - 15000).toISOString()
              }`,
            )
            .select("reference").maybeSingle();
          if (leaseError) throw leaseError;
          if (lease) await refreshPayment(db, order, config);
        }
        const { data: current, error: readError } = await db.from(
          "plus_payment_orders",
        )
          .select(
            "reference,status,fulfilled_at,environment,transaction_id,checkout_expires_at",
          )
          .eq("reference", order.reference).single();
        if (readError) throw readError;
        return reply(200, current);
      }
      if (body.action !== "create") {
        return reply(400, { error: "Operación inválida." });
      }
      const plan = config.plans.find((item) => item.id === body.plan);
      if (!plan) return reply(400, { error: "Plan inválido." });
      if (checkoutClient === "native" && !config.nativeRedirect) {
        return reply(503, {
          error: "Los pagos de esta versión todavía no están disponibles.",
        });
      }
      const { data: access, error: accessError } = await db.from("plus_access")
        .select("expires_at,revoked")
        .eq("auth_user_id", user.id).maybeSingle();
      if (accessError) throw accessError;
      if (
        access && !access.revoked &&
        Date.parse(access.expires_at) > Date.now()
      ) {
        return reply(409, {
          error: "Tu cuenta ya tiene Plus activo. Podrás volver a comprar cuando venza.",
        });
      }
      const { data: pending, error: pendingError } = await db.from(
        "plus_payment_orders",
      ).select("*")
        .eq("auth_user_id", user.id).eq("provider", "bold").eq("plan", plan.id)
        .eq("environment", config.environment)
        .eq("checkout_client", checkoutClient)
        .eq("amount_in_cents", plan.amount_in_cents).eq("status", "PENDING")
        .gt("checkout_expires_at", new Date().toISOString()).order(
          "created_at",
          { ascending: false },
        ).limit(1).maybeSingle();
      if (pendingError) throw pendingError;
      let order: PaymentOrder | null = pending;
      if (!order) {
        const { count, error: countError } = await db.from(
          "plus_payment_orders",
        ).select("reference", { count: "exact", head: true })
          .eq("auth_user_id", user.id).eq("provider", "bold").gte(
            "created_at",
            new Date(Date.now() - 3600000).toISOString(),
          );
        if (countError) throw countError;
        if ((count || 0) >= 10) {
          return reply(429, {
            error: "Has iniciado varios pagos. Inténtalo más tarde.",
          });
        }
        const { data: created, error: createError } = await db.from(
          "plus_payment_orders",
        ).insert({
          auth_user_id: user.id,
          plan: plan.id,
          amount_in_cents: plan.amount_in_cents,
          environment: config.environment,
          provider: "bold",
          checkout_client: checkoutClient,
        }).select("*").single();
        if (createError) throw createError;
        order = created;
      }
      if (!order) throw new Error("Missing payment order");
      if (!order.provider_link_id) {
        const linkId = await createPaymentLink(order, config);
        const { data: bound, error: bindError } = await db.from(
          "plus_payment_orders",
        )
          .update({ provider_link_id: linkId }).eq("reference", order.reference)
          .is("provider_link_id", null).select("*").single();
        if (bindError) throw bindError;
        order = bound;
      }
      if (!order?.provider_link_id) throw new Error("Missing payment link");
      const link = await refreshPayment(db, order, config);
      if (link.provider_status !== "ACTIVE") {
        return reply(409, {
          error:
            "Este pago ya se inició o terminó. Actualiza su estado antes de volver a pagar.",
          reference: order.reference,
        });
      }
      return reply(200, {
        reference: order.reference,
        checkout_url: checkoutUrl(order.provider_link_id),
        environment: config.environment,
      });
    } catch (error) {
      console.error(
        "Bold checkout failed",
        JSON.stringify(paymentDiagnostic(error)),
      );
      return reply(502, {
        error:
          "No pudimos consultar Bold. Actualiza el estado antes de intentar otro pago.",
      });
    }
  };
}

export function createWebhookHandler(
  database: DatabaseFactory,
  configuration: ConfigFactory = paymentConfig,
) {
  return async (request: Request): Promise<Response> => {
    if (request.method !== "POST") return new Response(null, { status: 405 });
    try {
      const config = configuration();
      if (Number(request.headers.get("content-length") || 0) > 65536) {
        return new Response(null, { status: 413 });
      }
      const raw = new Uint8Array(await request.arrayBuffer());
      if (raw.length > 65536) return new Response(null, { status: 413 });
      if (
        !validWebhookSignature(
          raw,
          request.headers.get("x-bold-signature"),
          config,
        )
      ) return new Response(null, { status: 401 });
      let event: unknown;
      try {
        event = JSON.parse(new TextDecoder().decode(raw));
      } catch {
        return new Response(null, { status: 400 });
      }
      if (!isRecord(event) || !isRecord(event.data)) {
        return new Response(null, { status: 400 });
      }
      if (event.data.merchant_id !== config.merchantId) {
        return new Response(null, { status: 401 });
      }
      if (
        !["SALE_APPROVED", "SALE_REJECTED", "VOID_APPROVED"].includes(
          String(event.type),
        )
      ) return Response.json({ received: true });
      const metadata = event.data.metadata;
      if (
        !isRecord(metadata) || typeof metadata.reference !== "string" ||
        (!uuidPattern.test(metadata.reference) &&
          !linkPattern.test(metadata.reference))
      ) {
        return Response.json({ received: true });
      }
      const db = database();
      const { data: order, error } = await db.from("plus_payment_orders")
        .select("*")
        .eq(
          uuidPattern.test(metadata.reference)
            ? "reference"
            : "provider_link_id",
          metadata.reference,
        ).eq("provider", "bold").eq(
          "environment",
          config.environment,
        ).maybeSingle();
      if (error) throw error;
      if (!order) return Response.json({ received: true });
      if (!order.provider_link_id) return new Response(null, { status: 503 });
      if (event.type === "VOID_APPROVED" && config.environment === "prod") {
        const transactionId = event.data.payment_id;
        const amount = event.data.amount;
        if (
          typeof transactionId !== "string" ||
          !/^[A-Za-z0-9_-]{1,200}$/.test(transactionId) ||
          (event.subject !== undefined && event.subject !== transactionId) ||
          (order.transaction_id !== null && order.transaction_id !== transactionId) ||
          !isRecord(amount) || amount.currency !== order.currency ||
          typeof amount.total !== "number" ||
          !Number.isSafeInteger(amount.total * 100) ||
          amount.total * 100 !== order.amount_in_cents
        ) return new Response(null, { status: 400 });
        const link = await getPaymentLink(order, config);
        if (
          !["PAID", "CANCELLED"].includes(link.provider_status) ||
          (link.transaction_id !== null && link.transaction_id !== transactionId) ||
          (link.transaction_id === null && order.transaction_id !== transactionId)
        ) return new Response(null, { status: 409 });
        const { error: voidError } = await db.rpc("apply_bold_transaction", {
          ...transactionArguments(link),
          p_transaction_id: transactionId,
          p_status: "VOIDED",
        });
        if (voidError) throw voidError;
        return Response.json({ received: true });
      }
      await refreshPayment(db, order, config);
      return Response.json({ received: true });
    } catch (error) {
      console.error(
        "Bold webhook failed",
        JSON.stringify(paymentDiagnostic(error)),
      );
      return new Response(null, { status: 503 });
    }
  };
}
