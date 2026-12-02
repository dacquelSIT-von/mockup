# Data flow

This document follows the current code from the user's action to its repository call and remote or local operation. Screens call repository interfaces; `App.kt` supplies the active implementations.

## 1. Application startup

1. Android's `MainActivity.onCreate()` calls `createDatabaseDriver(this)`. Desktop `main()` calls `createDatabaseDriver(databasePath)`.
2. Each entry point creates `AppDatabase` and passes it to `App(database)`.
3. `App` collects `supabase.auth.sessionStatus` in `LaunchedEffect(Unit)`.
4. Initializing status shows a progress indicator. Unauthenticated status shows `AuthScreen`. Authenticated status starts profile loading through `SupabaseProfileRepository.getCurrentProfile()`.
5. During composition, before the authentication/profile UI branches are chosen, `App` constructs both repositories. Feature screens are shown only after an authenticated session has a successfully loaded profile; otherwise the app shows authentication or profile-status UI.
6. A separate `LaunchedEffect(Unit)` tries a timed `items` select as a connectivity check. It logs a failure; it does not gate the app.

## 2. Email registration and login

1. User enters name (registration only), email, and password in `AuthScreen`.
2. The button checks the required fields, then starts a coroutine.
3. Registration calls `AuthService.register(fullName, email, password)`, which calls `supabase.auth.signUpWith(Email)` and includes `full_name` in user metadata.
4. Login calls `AuthService.login(email, password)`, which calls `supabase.auth.signInWith(Email)`.
5. `AuthScreen` displays a success or generic error message.
6. `App` observes the Supabase session status and advances to profile loading when a session becomes authenticated.

The included code does not show whether a database trigger creates the `profiles` row from registration metadata. That must be confirmed in the Supabase project or its missing schema/trigger source.

## 3. Google authentication

1. `SupabaseClient.kt` installs `ComposeAuth` and configures `googleNativeLogin(...)`.
2. `AuthScreen` calls `supabase.composeAuth.rememberSignInWithGoogle()` to obtain sign-in state.
3. The user presses “Continue with Google”; the screen calls `googleAuthState.startFlow()`.
4. On successful authentication, the same Supabase session observer in `App` sees the authenticated state and loads the profile.

There is no separate app-owned Google callback in the inspected Kotlin source. The configured Supabase Compose Auth plugin handles the flow; external Google/Supabase provider setup is also required.

## 4. Profile loading and role detection

1. Authenticated session status sets `isAuthenticated = true` and clears the prior profile.
2. `App` runs a `LaunchedEffect` and calls `SupabaseProfileRepository.getCurrentProfile()`.
3. The repository gets `supabase.auth.currentUserOrNull()`, then selects the matching `profiles` row by `id` using PostgREST.
4. A missing row returns `null`; `App` displays the missing-profile state. A request exception displays the retry/error state.
5. `normalizeUserRole(profile.role)` maps `STUDENT` and `STAFF`; other or null strings become `UNKNOWN`.
6. The profile role is passed to navigation and relevant screens. Database operations still need server-side authorization.

## 5. Reporting an item

1. User fills the form in `ReportItemScreen`.
2. The screen checks required fields and `foundDateValidationError(...)`, which validates the `YYYY/MM/DD` input and rejects future dates.
3. It creates a `FoundItem` and calls `repository.addFoundItem(newItem)`.
4. The active `SupabaseFoundItemRepository.addFoundItem()` gets the current authenticated user and inserts a `SupabaseItemInsert` row into the Supabase `items` table.
5. On success, the form shows a success dialog. Continuing invokes `onGoHome`; `App.kt` increments `itemsRefreshSignal`, prompting `HomeScreen` to reload.

The remote insert model does not send the client-generated item ID. The initial Supabase `items` table definition is not included in this repository, so the exact server-side ID default/generation mechanism cannot be verified from these files. The form also displays an optional contact-details field, but the current reporting path does not pass that value into `FoundItem` or `SupabaseItemInsert`; this code does not show it being stored elsewhere. The visible form states that photo upload is not available.

## 6. Browsing found items

1. `HomeScreen` or `FindItemScreen` runs a `LaunchedEffect` and calls `repository.getFoundItems()`.
2. `SupabaseFoundItemRepository.getFoundItems()` selects `items`, ordered by `created_at` descending.
3. Remote rows are decoded as `SupabaseItem` and mapped to `FoundItem`, including report type and status enums.
4. Home shows the first three returned items. Find filters the loaded list by text, category, location, and selected status.
5. Selecting an item invokes the callback to store it in `App.selectedItem` and navigate to `ITEM_DETAILS`.

## 7. Submitting a claim

1. From `ItemDetailsScreen`, user opens the claim form for an `AVAILABLE` item and enters a reason and identifying details.
2. The screen calls `repository.addClaim(newClaim)`.
3. `SupabaseFoundItemRepository.addClaim()` calls the Postgres RPC `submit_claim`, passing item ID, reason, and identifying details.
4. In `20261125223000_create_submit_claim_function.sql` (recreated by `20261125224000_fix_submit_claim_signature.sql`), the function gets claimant identity from `auth.uid()`, validates text, updates an available item to `CLAIM_PENDING`, and inserts the claim as `PENDING_REVIEW`.
5. The UI shows success and locally displays `CLAIM_PENDING` using `hasSubmittedClaim` in `ItemDetailsScreen`. This claim flow does not increment the shared `itemsRefreshSignal`. The remote item is fetched again when a screen subsequently loads items, for example when Home or Find Item loads its list.

The RPC does not trust a claimant ID supplied by the UI. SQL enforces the authenticated identity and atomically combines item and claim writes.

```mermaid
sequenceDiagram
    actor Student
    participant UI as ItemDetailsScreen
    participant Repo as SupabaseFoundItemRepository
    participant API as Supabase PostgREST
    participant DB as submit_claim SQL function
    Student->>UI: Enter reason and identifying details
    UI->>Repo: addClaim(claim)
    Repo->>API: RPC submit_claim(itemId, reason, details)
    API->>DB: Execute as authenticated user
    DB->>DB: Check user and text; set item CLAIM_PENDING
    DB->>DB: Insert claim as PENDING_REVIEW
    DB-->>Repo: Success or error
    Repo-->>UI: Return or throw
    UI-->>Student: Show success or error
```

## 8. Staff claim approval

1. `StaffClaimScreen` loads claims/items through the repository and shows pending claims.
2. Staff presses Approve. The screen calls `repository.reviewClaim(claim.id, "APPROVE")` in a coroutine.
3. `SupabaseFoundItemRepository.reviewClaim()` invokes the `review_claim` RPC.
4. `20261125230000_create_review_claim_function.sql` checks authentication, staff role, decision value, and pending claim state. It locks the item and claim while processing.
5. Approval marks the chosen claim `APPROVED`, other pending claims for the item `REJECTED`, and the item `RETURNED`.
6. The screen reloads the claims list and shows a success or error message.

## 9. Staff claim rejection

1. Staff presses Reject in `StaffClaimScreen`.
2. The screen calls `reviewClaim(claim.id, "REJECT")`, which uses the same `review_claim` SQL function.
3. The function checks staff authorization and pending status, then marks that claim `REJECTED`.
4. If other pending claims remain for the item, its status remains `CLAIM_PENDING`; otherwise it becomes `AVAILABLE`.
5. The screen reloads claim data and displays the result.

## 10. Submitting a dispute

1. `ItemDetailsScreen` shows “Report a concern” for a student when the item is `CLAIM_PENDING`.
2. `ClaimDisputeScreen` validates a trimmed explanation of 10–5,000 characters and lets the student optionally choose evidence images.
3. On submit, it calls `ClaimDisputeRepository.createOrResumeDraft(itemId, explanation)`.
4. `SupabaseClaimDisputeRepository` invokes `create_claim_dispute_draft_for_item`.
5. `20261130130000_create_claim_dispute_draft_for_item.sql` checks the authenticated student, item status, and eligible pending claims. It rejects zero or multiple eligible claims and does not allow a student to dispute their own claim. It creates or resumes a draft and returns its ID.
6. Once evidence uploads finish, the UI calls `finalizeDispute(draftId)`. The database verifies the draft/evidence requirements and changes the status to `OPEN`.
7. The screen shows confirmation and returns to item details.

## 11. Uploading dispute evidence

1. `ClaimDisputeEvidencePicker` selects/previews images and validates supported image data. The client picker limits selection to three images. Supported types are JPEG, PNG, and WebP; each image is limited to 5 MB.
2. The screen submits a draft before uploading. For each not-yet-uploaded image it calls `uploadEvidence(draftId, mimeType, bytes)`.
3. `SupabaseClaimDisputeRepository.uploadEvidence()` validates type/size again, then calls `reserve_claim_dispute_evidence` to reserve the path in the database. The SQL reservation function independently rejects reservations when the dispute already has three evidence rows.
4. It reads the reservation metadata from `claim_dispute_evidence` and uploads bytes to the private `claim-dispute-evidence` Storage bucket.
5. Migration policies restrict evidence uploads to reserved paths and reads to the reporter or staff under the defined conditions.
6. If upload completion is uncertain, the repository checks whether the object exists. It releases only confirmed-unused reservations; on ambiguous outcomes it keeps the reservation so a retry can be safe.
7. Once all selected images are uploaded, `finalize_claim_dispute` checks that the caller owns the draft, is a student, the dispute is still a draft, the related claim remains pending and belongs to another user, and all reserved images exist with matching metadata. It then changes the draft to `OPEN`. The UI includes a readback check in case finalization committed but its response failed.

```mermaid
sequenceDiagram
    actor Student
    participant UI as ClaimDisputeScreen and EvidencePicker
    participant Repo as SupabaseClaimDisputeRepository
    participant API as Supabase PostgREST
    participant DB as Dispute SQL functions
    participant Storage as Private evidence bucket
    Student->>UI: Enter explanation and select images
    UI->>Repo: createOrResumeDraft(itemId, explanation)
    Repo->>API: RPC create_claim_dispute_draft_for_item
    API->>DB: Validate student, item, pending claim; create/resume DRAFT
    DB-->>UI: dispute ID
    loop Each selected image
        UI->>Repo: uploadEvidence(disputeId, mimeType, bytes)
        Repo->>API: RPC reserve_claim_dispute_evidence
        API->>DB: Reserve path and metadata
        DB-->>Repo: object path
        Repo->>Storage: Upload bytes to reserved path
        Storage-->>Repo: Upload result
    end
    UI->>Repo: finalizeDispute(disputeId)
    Repo->>API: RPC finalize_claim_dispute
    API->>DB: Verify uploads and mark dispute OPEN
    DB-->>UI: Finalized dispute/readback
    UI-->>Student: Show submitted confirmation
```

The diagram omits retry branches for readability. The repository and screen preserve drafts and completed uploads after upload errors so a retry can continue.

## 12. Logging out

1. User presses Log out in `MyAccountScreen` and confirms the dialog.
2. `App.kt` provides a callback that launches a coroutine and calls `AuthService.logout()`.
3. `AuthService.logout()` calls `supabase.auth.signOut()`.
4. `App` observes `NotAuthenticated`, clears the profile state, and displays `AuthScreen`.
