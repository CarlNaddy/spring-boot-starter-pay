# Deployed specs

This directory describes **what is currently built and verified**. It is the
source of truth for the system's behaviour today.

It is intentionally empty right now: the repository is a pre-implementation
scaffold. Every capability is an open proposal under `openspec/changes/`.

When a change is merged and deployed, its delta specs
(`changes/<id>/specs/<capability>/spec.md`) are folded into
`specs/<capability>/spec.md` here and the change moves to `changes/archive/`.
