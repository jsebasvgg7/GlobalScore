import { createClient } from "npm:@supabase/supabase-js@2.86.0";
import { createCheckoutHandler } from "../_shared/bold-handlers.ts";

Deno.serve(createCheckoutHandler(() =>
  createClient(
    Deno.env.get("SUPABASE_URL")!,
    Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!,
    { auth: { persistSession: false, autoRefreshToken: false } },
  )
));
