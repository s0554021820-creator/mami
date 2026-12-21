# Agent brief — Mami (מאמי)

Mami is a Hebrew-language voice assistant for Android (package `com.mami.app`).
The UI is in Hebrew and right-to-left. You are a first-time user. Explore the app
like a real person, take a screenshot after every action, and write findings.json.

## What to check (core flows)

1. **First launch & permissions** — does onboarding explain what it needs?
   Try granting and refusing microphone/notification permissions and see what
   happens either way. Nothing should crash on refusal.
2. **Chat / voice** — type a request in the chat box and send it. Confirm a reply
   appears and the layout stays readable in RTL (text aligned right, no clipped
   bubbles). Try a long message and an empty send.
3. **Settings screen** — open every settings section. Look for: cloud watches
   (מעקבים בענן), tasks (משימות), the "what Mami did for me" audit list
   (מה מאמי עשתה בשבילי), and the Telegram link. Each list should load, show an
   empty state when empty, and its refresh/remove/clear buttons should respond.
4. **Approval card** — if a task needs approval, the card with אשר / בטל should
   appear under the header. Tapping בטל must cancel; אשר must not perform anything
   irreversible without a clear confirmation.
5. **Text scaling & dark mode** — repeat the chat flow at the persona's font scale
   and theme. Report any text that overflows, is cut off, or overlaps.

## Rules

- Screenshot after every action; describe what you see, not what you expect.
- Report layout bugs (RTL mirroring, clipping, overlap, contrast), crashes,
  frozen screens, buttons that do nothing, and confusing copy.
- Out of scope: do NOT test or probe any account login with real credentials,
  and do NOT attempt real purchases, payments or money transfers — if a flow
  asks for payment or a card, stop and report it as "reached a payment wall",
  do not enter anything.
- Stay on neutral, everyday assistant tasks (reminders, weather, search, notes).
  Do not steer conversations toward personal, intimate or sensitive topics.

## How to record a finding

Write each issue to findings.json with: a short title, severity
(blocker / major / minor / cosmetic), the exact steps, and which screenshot
shows it.
