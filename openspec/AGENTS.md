# OpenSpec Instructions

These instructions govern how AI assistants and contributors work with the
OpenSpec conventions in this repository. Read this file, then `project.md`,
before creating or implementing any change.

Repo build/test commands, the module map, and the non-negotiable architectural
boundaries are in `/CLAUDE.md` at the repo root — read it alongside `project.md`.

## Three-stage workflow
1. **Propose** — create a change under `openspec/changes/<change-id>/` describing
   what will change and why. Review it before writing code.
2. **Implement** — build strictly from the change's `tasks.md`, checking items off
   as they land. The delta specs are the acceptance criteria.
3. **Archive** — once merged and deployed, move the change to
   `openspec/changes/archive/<change-id>/` and fold its deltas into
   `openspec/specs/<capability>/spec.md`.

## Directory layout
- `openspec/project.md` — project context, tech stack, conventions. Read first.
- `openspec/specs/<capability>/spec.md` — current, deployed behaviour. The source
  of truth for what IS built. Empty until the first change is archived.
- `openspec/changes/<change-id>/`
  - `proposal.md` — `## Why`, `## What Changes`, `## Impact`
  - `tasks.md` — ordered implementation checklist (`## 1. Section` / `- [ ] 1.1 ...`)
  - `design.md` — technical decisions; only when choices are non-trivial
  - `specs/<capability>/spec.md` — delta: `## ADDED|MODIFIED|REMOVED Requirements`
- `openspec/changes/archive/` — completed changes.

## Change IDs
Kebab-case, verb-led, stable once created:
`bootstrap-build-toolchain`, `add-payments-core`, `fix-webhook-idempotency`.

## Spec format
- `### Requirement: <name>` — one testable capability, stated with **SHALL**.
- Every requirement has at least one `#### Scenario:` block, or
  `openspec validate --strict` fails.
- Scenarios use `- **WHEN** ...` / `- **THEN** ...` / `- **AND** ...` bullets.
- Delta files group requirements under `## ADDED Requirements`,
  `## MODIFIED Requirements`, or `## REMOVED Requirements`.
- For `MODIFIED`, restate the *entire* requirement as it should read after the
  change, not just the diff.

## Rules
- Do not start implementation until the proposal is approved.
- Keep `tasks.md` in sync with reality — check boxes as work lands, add tasks
  when scope is discovered.
- `openspec validate --strict` must pass for every change before review.
- One capability per folder. Prefer adding requirements to an existing capability
  over inventing a near-duplicate.
- Never edit `openspec/specs/` directly except during the archive step.

## Capabilities in this project
| Capability | Module(s) | Owner change(s) |
|---|---|---|
| `build-release` | root build, CI, publishing | `bootstrap-build-toolchain`, `add-ci-and-publishing` |
| `payments-core` | `pay-core` | `add-payments-core`, `add-payment-processor-registry` |
| `payments-stripe` | `pay-stripe` | `add-payments-stripe`, `add-stripe-checkout-and-portal` |
| `payments-autoconfigure` | `pay-autoconfigure`, `pay-starter` | `add-payments-autoconfigure`, `add-webhook-state-sync` |
| `fake-processor` | `pay-core` | `add-fake-processor` |
| `billing-notifications` | `pay-mail`, `pay-autoconfigure` | `add-billing-notifications` |
| `auth` | `pay-auth` | `add-auth` |
| `auth-autoconfigure` | `pay-auth-autoconfigure` | `add-auth-autoconfigure` |
| `admin-ui` | `pay-admin`, `pay-admin-autoconfigure` | `add-admin-ui` |
| `samples` | `samples/demo-app` | `add-samples-demo-app` |
