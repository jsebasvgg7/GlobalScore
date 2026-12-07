import { createClient } from "npm:@supabase/supabase-js@2.86.0";
import { createWebhookHandler } from "../_shared/bold-handlers.ts";

Deno.serve(createWebhookHandler(() =>
  createClient(
    Deno.env.get("SUPABASE_URL")!,
    Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!,
    { auth: { persistSession: false, autoRefreshToken: false } },
  )
));
