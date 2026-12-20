# Design

## Goals
Modern and minimal: ink on paper, one column, nothing that is not needed. Light and dark follow the phone.

## System
| Item | Rule |
|---|---|
| Colour | Ink, paper, muted, hairline, fill; red only for deletion and failure. Values in `ui/theme/Theme.kt` |
| Type | System font. Page title 30, hero 28, body 15, note 13, label 12 |
| Spacing | 4 dp grid, 20 dp side margin, 44 dp targets |
| Shape | Pill buttons and input, 16 dp soft surfaces, 24 dp sheets |
| Components | `Page`, `ListRow`, `SwitchRow`, `SectionLabel`, three buttons, `ConfirmSheet`, `MarkdownText` |
| Navigation | Chat is home. A menu button opens New chat, Chats, Models, Settings |

## Interaction
- Send becomes Stop while a reply is written; what was written is kept.
- Copy on every reply, Regenerate on the last.
- Deleting asks first, in a bottom sheet.
- With no model, the home screen leads to Models.

## Screens
Chat, Menu, Chats, Models, Settings. Screenshots in `docs/screenshots/`.

## Later versions
Screens for tools, permissions, memory and history (V2) were designed in the same language and are not built. The previous screens are in git history.
