# Receipt corpus (invented receipts)

This repository is public, so the corpus here holds **invented receipts only**. Each one copies the layout and
the typical OCR errors of a real receipt format the parser supports, with made-up products, prices, addresses,
VAT numbers and document numbers. They are pinned by `ReceiptCorpusTest` and `CategoryCorpusTest`, which run in
the public CI.

| File | Format it copies |
| --- | --- |
| `esempio-lidl.txt` | Lidl "documento commerciale": VAT rate glued to the price ("22%b3,58"), quantity on its own line ("Cad 1, 79 Pz. 2"), a price whose euros the OCR lost ("e,49"). |
| `esempio-conad.txt` | Conad: quantity and price before the name ("4 x 0,89 3,56"), VAT rates with decimals ("4,00%"), per-item discounts on two lines, list price and discount in brackets, TOTALE misread (12,20 for 12,29). |
| `esempio-conad-misto.txt` | The same receipt photographed next to another one: the other receipt's text is glued to the start of the footer lines. |
| `esempio-italmark.txt` | Italmark, old non-fiscal receipt with heavy OCR noise: "1TALMARK", O read as 0 and I as 1, prices on other lines, a voucher on the whole receipt, total missing its first digit. |
| `esempio-coop.txt` | Coop item lines only (no header, no total), with discounts, repeated items and VAT letters (one `B` read as `8`). |
| `esempio-pewex-lungo-1.txt`, `-2.txt` | Pewex long receipt in two overlapping photos: department lines ("MACELLERIA 7,50-", "GASTRONOMIA - 1,89") repeating the amount of the items below, a price moved to its own line at the bottom of the first photo, a "BUONO SCONTO 10%" after SUBTOTALE. |
| `esempio-discount-stampa-rotta-1.txt`, `-2.txt` | Long receipt in two photos from a till with a dead print column: the fifth letter of every line is broken ("SUBT JTALE", "TOTA.E OMPLESSTVO", "BURR ) FRESCO"), more than 20 rows in common, the amounts of the last product read one row too low. |

## Real receipts

The real receipts photographed by the app's user, and the tests pinned on them, live in a **private
repository** and never come here: they show what was bought, where and when. Before a change to the parser,
the categories or the piece merger is merged, the maintainer runs those private tests on top of the change
(see `DECISIONI.md`, 2026-12-01).

Rules: never edit a captured text to make a test pass. A bug reported on a real receipt gets its text added to the
private corpus first, with a failing test; when it helps the public tests, an invented receipt reproducing the same
layout is added here too.
