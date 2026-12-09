---
name: staff-chat
description: Use when designing or implementing the internal staff chat surface — the desktop StaffChatPanel where Front Desk and Manager message each other, its polling, badges, message bubbles, and input. Triggers for requests such as Redesign staff chat; Improve the team chat panel; Add real-time staff messaging; Fix staff chat polling or unread badge.
license: none
metadata:
  author: PurpleDev
  version: 1.0.0
---

# Staff Chat (internal team messaging)

Internal chat between Front Desk and Manager staff. Lives in the desktop app
(`src/main/java/com/sergis/resort/ui/StaffChatPanel.java`) and is backed by
`staff_chat_messages` (see `JdbcStaffChatRepository`, `StaffChatService`).

## 1. Surfaces

- **Desktop panel** `StaffChatPanel` — the only client. Opened from the nav
  rail under "GUEST MESSAGES" → "Staff chat" (permission-gated to
  `FRONT_DESK` and `MANAGER`).
- **No portal side** — staff chat is internal only. Do not expose it to guests.

## 2. Layout

```
┌──────────────────────────────────────────────────────┐
│  Staff chat                                           │
│  Front desk and manager messages                      │
│  status: "12 messages"               [Refresh]       │
├──────────────────────────────────────────────────────┤
│                                                       │
│   ┌─avatar─┐  Name                                 │
│   │  AB    │  message text                          │
│   └────────┘  10:42 AM                               │
│                                                       │
│                                    ┌──────────────┐  │
│                                    │ my message   │  │  (accent bubble, right)
│                                    └──────────────┘  │
│                                    10:43 AM           │
│                                                       │
├──────────────────────────────────────────────────────┤
│  [ Type a message to the team…            ] [Send]   │
└──────────────────────────────────────────────────────┘
```

- Top: page title, subtitle, status line, Refresh action (right).
- Center: scrollable message list (`BoxLayout.Y_AXIS`), newest at bottom,
  auto-scroll on refresh.
- Bottom: single-line input + Send. Enter key submits.

## 3. Components

- `MessageBubble.create(text, self, senderLabel, avatarInitials, timeText, maxWidth)`
  for every row. Self = right-aligned accent bubble; others = left-aligned
  surface bubble with avatar + name.
- `Theme` tokens for all colours/fonts; never hard-code hex.
- `Ui.pageTitle` / `Ui.pageSubtitle` / `Ui.sectionLabel` for text.

## 4. State machine (panel)

| State | Trigger | UI |
|---|---|---|
| Loading | first open / refresh | status "Loading…" |
| Empty | no messages | status "No messages yet. Start the conversation." |
| Populated | rows returned | status "N messages" |
| Error | DB failure | status "Messages could not be loaded. Check the database and press Refresh." (logged, no modal) |
| Sending | Send pressed | input cleared optimistically only after success; disable Send while in flight |

Rules:
- Refresh failures are reported in the status line, never as a modal, because
  the panel polls in the background.
- Never block the EDT; use `Async.run` / `Async.runQuietly`.

## 5. Polling & badges

- `Timer(30_000, refresh)` repeats; stopped on window close.
- Nav badge (`refreshStaffChatBadge`) counts messages whose sender is not the
  current user and whose `createdAt` is after `staffChatSeen`.
- Opening the screen sets `staffChatSeen = now` and clears the badge.
- Keep polling as the baseline; a future Socket.io client (enhancement 3.4)
  may replace it, with polling as fallback.

## 6. Interactions

- Enter in input → send; Send button → send.
- Refresh button → manual refresh.
- F5 (menu) → refresh current screen.
- Auto-scroll to bottom after render.

## 7. Accessibility & UX

- Placeholder text on input.
- Focus returns to input after send.
- Do not show stack traces; log via `LOG.warning`.
- Keep max bubble width `min(460, viewport*2/3)` (see `maxBubbleWidth`).

## 8. Proposed design refinements (not yet shipped)

- Date separators between days ("Today", "Yesterday", "Mon 9 Dec").
- Group consecutive messages from the same sender (hide repeated avatar/name).
- Typing indicator while a teammate is composing.
- Read receipts / "seen" marker.
- Search/filter by sender or keyword.
- Configurable poll interval via settings.

## 9. Testing

- Panel is Swing; cover service layer (`StaffChatService`) with unit tests
  using `InMemoryStaffChatRepository`.
- Verify unread-count logic and `staffChatSeen` reset.
- No DB in panel tests; fake the service.

## 10. Checklist for a change here

- [ ] Uses `Theme` tokens, no hard-coded colours
- [ ] No DB or socket access in the panel; goes through `Services`
- [ ] Background refresh failures are non-modal
- [ ] Poller stopped on close
- [ ] Badge updates on open and on refresh
- [ ] Enter submits, input clears only on success