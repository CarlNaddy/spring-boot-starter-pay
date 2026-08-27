// Server-rendered Thymeleaf admin UI (browse + refund/subscription/webhook-retry
// actions + audit log). Opt-in; not part of pay-starter. No dependency on
// pay-auth — admin access is a configurable Spring Security authority.
//
// Filled in by the `add-admin-ui` change.

dependencies {
    api(project(":pay-core"))
}
