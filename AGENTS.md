## Commit conventions

- Keep each commit focused on one logical change. Group related files and
  split unrelated changes into separate commits.
- Review `git diff --staged` and run the checks relevant to the change.
- Write a short English subject in sentence case. Start with a past-tense
  verb and describe what changed. Omit prefixes such as `feat:` and `fix:`.
- Use the subject alone for straightforward changes. Add a body when the
  reason or tradeoff needs context.

Examples:
- Aligned header and footer content with the page
- Restored scroll after heading navigation
- Removed redundant header and footer classes
