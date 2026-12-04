This is a Kotlin Multiplatform project targeting Android, iOS.

* [/iosApp](./iosApp/iosApp) contains an iOS application. Even if you’re sharing your UI with Compose Multiplatform,
  you need this entry point for your iOS app. This is also where you should add SwiftUI code for your project.

* [/shared](./shared/src) is for code that will be shared across your Compose Multiplatform applications.
  It contains several subfolders:
  - [commonMain](./shared/src/commonMain/kotlin) is for code that’s common for all targets.
  - Other folders are for Kotlin code that will be compiled for only the platform indicated in the folder name.
    For example, if you want to use Apple’s CoreCrypto for the iOS part of your Kotlin app,
    the [iosMain](./shared/src/iosMain/kotlin) folder would be the right place for such calls.
    Similarly, if you want to edit the Desktop (JVM) specific part, the [jvmMain](./shared/src/jvmMain/kotlin)
    folder is the appropriate location.

### Running the apps

Use the run configurations provided by the run widget in your IDE's toolbar. You can also use these commands and options:

- Android app: `./gradlew :androidApp:assembleDebug`
- iOS app: open the [/iosApp](./iosApp) directory in Xcode and run it from there.

### Running tests

Use the run button in your IDE's editor gutter, or run tests using Gradle tasks:

- Android tests: `./gradlew :shared:testAndroidHostTest`
- iOS tests: `./gradlew :shared:iosSimulatorArm64Test`

### GlobalScore Plus

The home header opens a native plans preview. The verification icon stays centered
and its small PLUS badge sits at the top right. Theme selection remains in Profile.
The plans page follows the designer's violet layout, with a monthly/annual switch,
a translucent outlined price card, and no bottom navigation. The back arrow returns
to the previous screen, and bottom spacing respects the system safe area. It lists match analysis/probabilities, personalized names/profile borders,
and match predictions until kickoff (Free closes 30 minutes earlier). Profile cosmetics require the third migration described below.
The page offers monthly and annual selection with proposed launch prices of
US$4.99/month and US$49.99/year. These are preview copy, not live store prices.

Purchasing is explicitly unavailable until Google Play Billing and server-side
verification are connected. The app now checks `get_my_plus_access` and loads
percentages through `get_my_plus_probabilities` only while access is valid.
Without Plus, the percentage switch is disabled and offers the plans page;
entering score predictions and earning points remain free.
Errors fail closed and provide retry; expiration clears the displayed percentages.

Apply `supabase/migrations/202611290001_plus_access.sql`, then
`supabase/migrations/202611290002_protect_plus_probabilities.sql` before testing access.
It adds `plus_access`, keyed by the Supabase Auth UUID (not the public profile ID),
with `expires_at` and `revoked`. Clients can read only their own row and cannot
grant themselves Plus. Only a trusted backend/service role may write access.
No migration has been applied remotely by this change.

The isolated database access test can be run from the repository root with
`python3 supabase/tests/plus_access_test.py` (requires local PostgreSQL tools).
It creates a temporary cluster, never connects to the production database,
and checks active, missing, expired/revoked access, RLS, and client write denial.

The second migration removes client SELECT permissions on probability columns,
including explicit column grants. Basic match columns keep authenticated SELECT
and their existing RLS. Web queries use the `matches_public` security-invoker view,
which excludes probabilities; match creation/result updates stay on the base table
and retain their existing policies. Percentages come only from the Plus RPC.
The migration reloads PostgREST's schema cache for embedded predictions.

Deploy the new web alongside the second migration: old web builds using wildcard
SELECT on `matches` will fail after column permissions are tightened. Verify
pending match lists, embedded predictions, history/export, notifications and admin
creation/finishing on the real Supabase project. Audit any additional exposed
views or RPCs outside this repository for alternate probability read paths.

The web `/plus` page and the native page describe the same access. All probability
controls (including both profile settings layouts) require Plus. Session changes,
expiration, polling and foreground refresh clear stale access. Live payments remain pending work.

Before launch, load localized prices from Play,
verify and acknowledge purchases on the backend, synchronize subscription lifecycle
events into Supabase, and enforce access on the server. Restore purchases and legal
subscription details must be included with the live purchase flow.

---

Learn more about [Kotlin Multiplatform](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html)…

### Plus profile customization

Apply `supabase/migrations/202611290003_plus_profile_styles.sql` after the first two
Plus migrations. No remote migration is applied automatically.

Edit Profile offers separate color choices for the avatar halo and glowing name,
with six accessible light/dark palette pairs and independent effect switches.
The dedicated **Guardar estilo Plus** button saves these preferences separately
from normal profile fields. The same RPC contract is used by React web and the
shared native code (Android and browser `/native/`).

The database derives ownership from the signed-in Auth user; clients cannot write
the styles table directly or choose another account. Saving requires active Plus.
Public style reads expose only profile IDs and permitted style keys, never billing
dates or Auth IDs. Expired/revoked accounts retain their choices but public reads
return no effect. Both clients refresh visible styles periodically and on revisits.

Effects are static, subdued glows; they do not change scores, positions or titles.
The PostgreSQL test checks validation, ownership, expiry/revocation, persistence,
re-activation, disabling effects and unchanged ranking points.

For the local `/native/` production build, a worker heap exhaustion was resolved
with a per-command Node limit (no persistent machine setting):

```bash
# Run from mobile/
NODE_OPTIONS=--max-old-space-size=6144 ./gradlew :shared:jsBrowserDistribution --offline
```

Copy the production distribution into `public/native/` before building/publishing
the React site; its output is served as static files and is not rebuilt by Vite.

### Match prediction deadlines

`supabase/migrations/202612030001_plus_prediction_deadlines.sql` adds `matches.kickoff_at`
and the authenticated `save_match_prediction` RPC. Free closes 30 minutes before
kickoff; active Plus closes at kickoff. The server checks ownership, the expected
profile ID and actual server time on every write. Expired or revoked Plus uses the
Free deadline without deleting existing predictions. Offline inserts cannot
replace an existing prediction and are checked when they reach the server.

The admin uses Colombia time (`America/Bogota`, UTC−5). The migration derives
kickoff from existing `date` and `time`, then derives the Free `deadline`.
Review those existing values before applying it. It aborts if pending matches
have no valid kickoff. Existing predictions and earned points are not backfilled.

Production activation requires an audit of the actual matches/predictions schema,
RLS and triggers, which are not fully versioned here. The security-definer RPC
checks ownership and deadlines independently of legacy deadline RLS. Any other
existing restrictions must be preserved when reconciling that audit; legacy
triggers may also need adjustment. No remote migration was applied by this change.
Apply the reviewed migration after the previous Plus migrations and coordinate
it with the updated web/mobile clients. These clients require the new column/RPC.

Local checks: `python3 supabase/tests/prediction_deadlines_test.py`,
`node src/shared/utils/tests/predictionDeadline.test.js`, and from `mobile/`,
`./gradlew :androidApp:assembleDebug :shared:testAndroidHostTest`.
The PostgreSQL check uses a temporary local cluster and never connects remotely.
