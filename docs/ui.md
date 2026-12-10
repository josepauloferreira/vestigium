# UI rules

Vestigium looks like a macOS document window: a grey source-list sidebar next to a white ledger made of hairlines.
The direction comes from studying Apple, Linear, Stripe, Vercel, Notion and Raycast, plus Apple's interface guidelines.
Their principles are clarity, deference to the content, depth through surfaces, and attention to every state.
Every rule below has its reason; change a rule only together with its reason. Tokens live at the top of `static/css/app.css`.

## Colour

- **Blue `#0a66d1` means "you can act here", and nothing else.** It marks links, the primary button, focus rings and the active navigation icon. Item names in tables stay black so 175 rows do not turn into a wall of links.
- **Green, red and amber mean stock direction only.** Green is in (entry, return), red is out (exit), amber is adjustment, and grey is neutral (opening stock, reversal). An exit is normal work, never shown as an error.
- **Amber also marks "someone should act"**: the "Para repor" and "Itens zerados" figures and the "repor" flag. It always comes with an icon or a word, so it never reads as an adjustment by colour alone.
- **Chart bars are graphite, not blue.** A bar is a reading, not a control. Bars are relative to the largest row, and the exact figure always sits next to it.
- **Status is never colour alone.** Each movement tag has an icon and a word, and quantities carry `+` or `−` (the true minus sign).
- **Neutrals are cool and tinted, never pure grey.** Text has three tiers (`#1d1d1f`, `#56565e`, `#6e6e76`), all AA on white and on the sidebar.

## Type

- **System fonts only.** The stack starts with Segoe UI Variable Text/Display on Windows 11 and falls back to Segoe UI and Linux faces. It works offline and needs nothing downloaded.
- **Only weights 400, 600 and 700.** Windows 10 has no 500, and 300 looks spindly under ClearType. Weight never changes on hover or selection, because that shifts the layout.
- **Body text is 14px.** Page titles are 28px/700 with tight tracking. The one big number per screen is 48px/600.
- **Every figure is tabular and right-aligned.** Numbers use pt-BR format (`1.234,5`). In tables the unit is its own column, so the digits stay aligned.
- **Headers and group labels are 12px/600 in normal case.** Tracked uppercase "eyebrows" are a template tell.

## Layout and hierarchy

- **Be bold in one place per screen.** On an item it is the balance. On Lançar it is the item lines with their live "13 → 10 pares" preview. On Início it is a single line of figures.
- **No cards around tables, forms or metrics.** Ledgers are hairlines on white. Metrics are one inline line where each value is a link to the list it counts, coloured only when someone should act.
- **A number field keeps its unit beside it, not inside it.** Units like "unidades" are too long to overlay a short field without covering the digits.
- **At most one primary button per screen, sized to its label.** Its label says what happens: "Registrar saída", "Confirmar importação", "Estornar movimento".
- **Radii come only from 4/6/8/12px.** No pill buttons, no 16–24px "friendly" corners.
- **Depth comes from the surface, not shadows.** The grey sidebar sits against white content, and shadows appear only on controls, popovers and dialogs.

## States and behaviour

- **Every state is designed:** hover (only on devices that hover), pressed, focus ring, disabled, submitting ("Registrando…", with the button width locked), errors next to the form with the typed values kept, empty states that say why and what to do, and success shown near the action (the toast after Lançar links to the movement).
- **Destructive actions ask in a dialog that says what will happen.** Cancel has the initial focus.
- **Motion only answers the user**, in 80–240ms. Nothing animates on page load, table-row hover is instant, and reduced motion, transparency and contrast preferences are each honoured.
- **Keyboard:** `/` focuses search, Enter submits a form, and Ctrl+Enter registers on Lançar.
- **The operator lands on Lançar; the viewer lands on Início.**

## Thymeleaf note

Thymeleaf 3.1 evaluates fragment parameters, `th:data-*`, `th:attr` and SVG link attributes in restricted mode, where `@bean` calls fail. Prepare those values in the controller. Movement-type icons are CSS masks selected by class (`tag-EXIT`…), for the same reason.

Icons come from Lucide (ISC licence), inlined as an SVG sprite in `templates/fragments/icons.html`.
