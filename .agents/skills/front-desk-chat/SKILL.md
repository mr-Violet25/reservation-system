---
name: front-desk-chat
description: Use when designing or implementing the front-desk guest chat surface — the desktop ChatPanel that triages and replies to online conversations, plus the portal floating chat widget guests use. Triggers for requests such as Redesign the chat inbox; Improve guest chat triage; Add conversation filters or assignment; Redesign the portal chat widget; Fix chat badges or reply flow.
license: none
metadata:
  author: PurpleDev
  version: 1.0.0
---

# Front-Desk Chat (guest conversations)

Two cooperating surfaces:

- **Guest side (portal):** floating chat widget on the public site
  (`portal/public/index.html` + `portal/public/app.js` + `portal/public/style.css`)
  backed by `portal/src/socket/chat.js` and `portal/src/chat/dialogue.js`.
- **Staff side (desktop):** `ChatPanel` inbox where Front Desk / Manager read
  the history and reply. Backed by `ChatService` / `JdbcChatRepository`.

The portal bot answers first; conversations that need a human are handed off
(`WAITING_STAFF`) and appear in this inbox.

## 1. Desktop inbox (`ChatPanel`)

### Layout

```
┌──────────────────────────────────────────────────────────────────────┐
│  Chat                                                                │
│  N conversations waiting                                             │
│  status: "Select a conversation to read and reply."     [Refresh]     │
├────────────────────────┬─────────────────────────────────────────────┤
│ Conversations          │ Messages                                     │
│ (waiting first)        │                                              │
│ ┌──────────────────┐   │   avatar  Guest name                         │
│ │ #12  Guest       │   │   bubble …                                   │
│ │ last msg preview │   │   10:42                                      │
│ │ Waiting · 10:42  │   │                                              │
│ └──────────────────┘   │   ──────── AI (bot) ────────                │
│                        │                                              │
│                        │                          [my reply] 10:43    │
│                        │                                              │
├────────────────────────┴─────────────────────────────────────────────┤
│  [ Type your reply and press Send…                       ] [Send]    │
└──────────────────────────────────────────────────────────────────────┘
```

- Split pane, weight 0.45 (list) / 0.55 (thread), divider ~420px.
- Left: table with columns `#`, `Guest`, `Last message`, `Status`, `Updated`.
  Last-message cell compresses to 48 chars with ellipsis + tooltip.
- Right: message thread (bubbles) + reply input.

### Triage (enhancement 3.3, target)

- Filters above the list: **Waiting / Mine / All**.
- "Assign to me" action; row lock so two staff cannot reply at once.
- Sort by priority desc, then age asc.
- Show `handoff_reason` and `priority` (payment/booking problem = 2,
  group event = 1, else 0) as a badge/colour.

### Message rendering

- Guest = left bubble (surface) with name + time.
- AI = left bubble labelled "(AI)".
- Staff = right accent bubble.
- Max bubble width `min(460, viewport*2/3)`.

### States

| State | UI |
|---|---|
| No conversations | "No conversations waiting for a reply." |
| Loading | (none modal) |
| Selected | thread loaded, reply enabled |
| Unselected | reply disabled, "Select a conversation first." on send |
| Stale selection | if selected conversation leaves the waiting list, clear pane |

### Interactions

- Row selection → load messages.
- Enter in reply field → send; Send button → send.
- Refresh → reload list + keep selected thread in sync.
- Poller (`OnlinePoller`) refreshes the inbox and updates the nav badge.

## 2. Portal widget (guest)

### Layout

```
┌──────────────────────────────────┐
│  [S] Sergi's Assistant   ● online │  (header)
│                                  │
│  AI  Hello, welcome…              │  (message list)
│                                  │
│  [ quick reply ] [ quick reply ]  │  (quick starters)
│                                  │
│  [ Type your message…      ][→]  │  (input)
└──────────────────────────────────┘
      floating button (bottom-right)
```

- Floating button bottom-right with unread badge.
- Panel is a dialog (`role="dialog"`, `aria-label`).
- Header: avatar "S", status dot + "AI assistant online", title.
- Messages: `.message.ai` / `.message.user` with avatar + bubble + time.
- Quick replies row above input.
- Input form with required text + send button.

### Behaviour

- Opens/closes on floating button; close button inside.
- Guided messages (from booking widget) are stored without an AI reply.
- Handoff shows SLA ("reply within N minutes during office hours") and that
  messages are saved.
- CSAT prompt (`csat` payload) after resolution when `chat_csat_enabled`.

## 3. Design tokens

- Desktop: `Theme` (lagoon ink, warm paper, burnt coral). See
  `Theme.java` for the full palette and font pairing.
- Portal: CSS custom properties in `:root` (see `portal/public/style.css`);
  mobile-first breakpoints at 375 / 768 / 1024 / 1440.

## 4. Priority & handoff reasons

| Priority | Reason |
|---|---|
| 2 | payment / booking problem |
| 1 | group event |
| 0 | other |

Handoff reasons: explicit `human`/`agent`/`front desk` request, or 3rd
consecutive misunderstanding (`repeated_misunderstanding`).

## 5. Accessibility

- Desktop: focus, keyboard (Enter sends), tooltips on truncated cells.
- Portal: `aria-label`, `aria-expanded`, `aria-controls`, focus states,
  `prefers-reduced-motion`, WCAG AA contrast, skip-to-content on the page.

## 6. Proposed design refinements (not yet shipped)

- Conversation assignment filters and "Assign to me" (3.3).
- Real-time staff replies via Socket.io, polling fallback (3.4).
- Priority colour coding and SLA countdown in the inbox.
- Typing indicator and delivery status in the portal widget.
- Mobile-responsive portal widget (bottom sheet on small screens).

## 7. Testing

- Desktop: service-layer tests with fakes; no DB in panel tests.
- Portal: `portal/test/chat.test.js`, `dialogue.test.js`, `nlu.test.js`,
  `slots.test.js`. Add UI smoke via `portal/scripts/visual-audit.js`.

## 8. Checklist for a change here

- [ ] Desktop uses `Theme` tokens; portal uses CSS variables
- [ ] No secrets or stack traces leaked to the guest
- [ ] Handoff path considered (when should a human take over?)
- [ ] Badge counts stay consistent after refresh
- [ ] Polling fallback retained when adding real-time transport