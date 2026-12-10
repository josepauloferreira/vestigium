# UI rules

The screens look like a stock card ("ficha de estoque"): light, dense, numbers first. These rules exist because the
first version looked generic (equal-weight buttons, full-width blue buttons, balances lost in the layout). Each rule has
its reason; change a rule only together with its reason.

## Palette

| Name | Hex | Use |
| --- | --- | --- |
| Ink | `#1b1f24` | Text and the single primary button per screen. A dark button reads as "the action", unlike a default blue. |
| Paper | `#ffffff` | Background. No cream: cream plus serif is a stock AI look. |
| Rule | `#dfe2e6` | Table lines and field borders. Ledgers are made of lines, not cards. |
| Muted | `#5d6670` | Secondary text, column headers, zero balances. |
| In | `#1d7348` | Movements that add stock (initial, entry, return, positive adjustment). |
| Out | `#b3261e` | Movements that remove stock (exit, negative adjustment). |
| Adjust | `#9a5b00` | Adjustments and warnings (short balance). |

Movement type is shown twice, as a colored left marker and as the colored label, so it never depends on color alone.

## Type

- One family: the system UI sans. Offline-safe on the work PC, and nothing to load.
- All quantities, balances, dates and money use `font-variant-numeric: tabular-nums` and are right-aligned, so columns can be compared.
- Body 16px with 1.5 line height. Table rows are compact (about 36px) because the operator scans many rows.
- Column headers are muted, semibold and in normal case. No tiny uppercase eyebrows.

## Hierarchy

- Be bold in one place per screen. On an item, that is the balance (large number plus unit). On the entry screen, it is the item field with its live balance.
- One primary (Ink) button per screen, sized to its label, never full width. Other actions are outline buttons or text links.
- Buttons say what happens: "Registrar saída", "Confirmar importação", "Estornar movimento". Never "Enviar" or "Submit".

## Behaviour

- The operator lands on the entry screen ("balcão"). The viewer lands on the stock list.
- The entry form starts with one item line; "adicionar item" adds more. Enter submits.
- Errors say what went wrong and what to do, next to the form, keeping what was typed. Empty states say why they are empty and what to do.
- Visible keyboard focus everywhere. No decorative motion.
- Quantities are shown with their unit in the right number: "1 par", "13 pares", "7,5 litros".
