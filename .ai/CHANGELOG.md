# Changelog

## Unreleased
- Design docs: multi-tenant ERD, 5-role permission matrix, tuition rules with 5 worked examples (IOC 938).
  Decision: shared schema with `org_id` plus composite foreign keys, so cross-tenant links fail in the database too.
- Design: Free (0đ), Premium (99.000đ), Business (299.000đ) monthly plans, attached to the organization.
  Decision: VietQR auto-confirmation and fee reminders are free; the AI assistant is out of scope; MVP activates plans manually.

## 0.1.0 – 2026-12-28
- Initial runnable base code (T01 / IOC task "Tạo base code").
