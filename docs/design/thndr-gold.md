# Thndr gold and the Thndr gold calculator

**Owner decision, 9 December 2026.** Approved design: [Daftar Thndr Gold](https://claude.ai/artifact/LUqMM66URcSYF9uq3Jo57D)
(seven frames: Investments, Thndr gold, Record purchase, Record sale, Calculator, Explanation sheet, Calculator in
English/dark). This extends [Phase 24](phase-24-investments.md); stocks and funds accounts keep their behaviour.

## Decisions

- Thndr gold lives in the **Gold tab** (owner's decision, 10 Dec, after trying the first build): one Thndr card after the
  physical holdings, also shown with an empty ledger. Its value is part of the GOLD category, so «قيمة الذهب», Home and
  the zakat breakdown count it as gold. Investments is back to stocks and funds only.
- Thndr gold is **one ledger** of purchases and sales; there is no gold account entity.
- Remaining grams are valued at the app's **24K sell price** (live, then last cached, then manual), the same quote the
  Gold category uses. The difference from the remaining cost is shown as «لو بعت دلوقتي: ربح/خسارة ⁦…⁩ (⁦…%⁩)» ("If you sold now: …"),
  magnitudes only (the word carries the sign), with an (i) explanation; while values are hidden the whole line is masked. Without a usable 24K
  quote the gold is unvalued, exactly as physical gold is.
- The calculator records nothing and lives inside the Thndr gold screen.

## Formulas

All values are exact `Decimal`. A division happens at most once per output and last, at 20 fractional digits
(`Decimal.divide`); everything is rounded HALF_UP to two places only for display.

Purchase: `value = price × grams`, `fee = value × fee% / 100`, `total = value + fee`, `costPerGram = total / grams`
(= its break-even sell price). Fee and total are stored with each purchase. Sale: `proceeds = price × grams − fee`
(Thndr's sell fee is 0% today, editable). Several purchases give a quantity-weighted average cost per gram including
fees. A sale removes `remainingCost × gramsSold / remainingGrams` from the cost; selling everything removes all of it.
Net profit = proceeds − cost of the grams sold; profit % = net profit / that cost. A ledger may never sell more grams
than it holds at that date; every write re-checks the whole ledger.

Calculator (`fee% = 1.5` and `spread% = 1.3233` by default, both editable):

```text
actualCostPerGram          = price × (1 + fee)
breakEvenSellPrice         = actualCostPerGram
estimatedBreakEvenAskPrice = breakEven / (1 − spread)
profitPerGram              = currentSell − actualCost        (the spread is never deducted from an entered sell price)
netProfit                  = profitPerGram × grams
profitPercent              = (currentSell / actualCost − 1) × 100
targetSell(r)              = actualCost × (1 + r),  r ∈ {0, 1, 2, 3, 5, 10, 15, 20}%
estimatedAsk(r)            = targetSell(r) / (1 − spread)
```

Acceptance example: price 6,836, fee 1.5%, spread 1.3233% → fee per gram 102.54, actual cost and break-even 6,938.54,
estimated break-even ask ≈ 7,031.59. The **required rise ≈ 2.86%** is measured on the displayed (ask) price: from the
6,836 you bought at to the 7,031.59 ask at which the bid reaches break-even (7,031.59 / 6,836 − 1). Measured against
break-even it would be 1.34%, and the bid itself only needs to rise 1.5% above 6,836. Profit starts once the actual sell
price exceeds break-even.

Ask is the price you buy at; bid is the price you sell at. The spread default comes from a real trade (ask 6,836,
executed bid 6,745.54 → 90.46 per gram ≈ 1.3233%). It is not an official figure.

## Copy

| Context | العربية | English |
|---|---|---|
| Break-even explanation | سعر التعادل هو أقل سعر يمكنك بيع الذهب عنده لاسترداد رأس مالك شامل عمولة الشراء. أي سعر بيع أعلى منه يمثل ربحًا صافيًا. | Break-even is the lowest price you can sell your gold at and get back everything you paid, including the purchase fee. Any higher sell price is net profit. |
| Estimate warning | سعر الشراء المعروض المتوقع تقديري، نظرًا لأن فرق سعر الشراء والبيع قد يتغير، كما أن السعر النهائي يعتمد على وقت تنفيذ الأمر. | The expected displayed buy price is an estimate: the gap between buy and sell prices can change, and the final price depends on when your order executes. |

The remaining strings follow the frames.

## Compare a sale with a chosen buy (owner approved, 10 Dec 2026)

Owner chose option B: each sale stores the buy it is compared with (default the latest buy on or before the sale date, changeable). Sales saved before this change have no stored buy: they compare with the latest eligible buy automatically until edited (null = legacy default); a stored id whose buy was deleted shows 'comparison unavailable' and is never silently replaced.

Read `ThndrTradeScreens.kt`, `ThndrGoldScreens.kt`, `ThndrParts.kt`, formatters, strings and `docs/design/thndr-gold.md`. No files changed.

1. **Sell editor:** Add a full-width `DaftarSelectField` immediately below fee/date, before the proceeds breakdown. Label: **«مقارنة بشراء»**. Open a scrollable, single-choice bottom sheet; selecting an option closes it.

   List buys newest-first, dated **on or before** the sale’s Cairo date, including buys with different quantities. Each option: full date first; `⁦3.6358 جم⁩ × ⁦6,600.84 ج.م/جم⁩` beneath; then fee-inclusive cost `⁦6,699.85 ج.م/جم⁩`.

   Default new sales to the latest eligible buy. Until manually changed, follow sale-date changes; afterward preserve the choice while eligible. Persist the buy ID with the sale.

   No eligible buy: disable the selector, show the empty message, and preserve chronological inventory validation. Deleted reference: show “comparison unavailable”; never silently substitute. Edited reference: recalculate using its current fee-inclusive cost. If either date changes so the buy becomes ineligible, invalidate the comparison and require another eligible choice before saving. Existing saved sales remain readable.

   Calculate `netProceeds − soldGrams × buy.effectiveCostPerGram`, using unrounded values; round only for display.

2. **Operations row:** Keep the sale badge, quantity × price and sale date. Beneath that identity, use a full-width, start-aligned two-line result stack, separated by `DaftarSpacing.xxs`:
   
   - **«بمتوسط التكلفة: ⁦−1,125.53 ج.م⁩»** — `ledgerValue`; signed amount red/green, zero muted.
   - «مقابل شراء ⁦19⁩ نوفمبر: ⁦+166.11 ج.م⁩» — `fineText`, coloured by its sign like the average line (owner change, 10 Dec 2026: green gain, red loss; muted when hidden, even or unavailable).

   Include the year when different from the sale year. Allow wrapping, never truncate amounts. Mask both results and remove sign-dependent colour when hidden.

   The existing detail/edit screen retains its primary `ResultBlock`, explicitly labelled average-cost; place the neutral comparison directly below it. Update both previews live.

3. **Summary:** «ربح محقق من البيع» stays **average-only**. Selected-buy comparisons never contribute to totals or alter remaining cost.

4. **Strings:** Keys below use prefix `thndr_`. `{date}` uses existing localized formatting with isolated day/year; wrap every numeric-plus-unit run in LRI/PDI (`⁦…⁩`).

| Key | AR | EN |
|---|---|---|
| compare_buy | مقارنة بشراء | Compare with a buy |
| compare_choose | اختر عملية شراء | Choose a buy |
| compare_option | {date} · ⁦{grams} جم⁩ × ⁦{price} ج.م/جم⁩ | {date} · ⁦{grams} g⁩ × ⁦{price} EGP/g⁩ |
| compare_cost | شامل العمولة: ⁦{cost} ج.م/جم⁩ | Including fee: ⁦{cost} EGP/g⁩ |
| compare_empty | لا يوجد شراء في تاريخ البيع أو قبله | No buy on or before the sale date |
| compare_invalid | الشراء المختار غير متاح للمقارنة. اختر شراءً آخر. | Selected buy unavailable for comparison. Choose another. |
| compare_unavailable | المقارنة غير متاحة | Comparison unavailable |
| result_average | بمتوسط التكلفة: ⁦{amount} ج.م⁩ | At average cost: ⁦{amount} EGP⁩ |
| result_comparison | مقابل شراء {date}: ⁦{amount} ج.م⁩ | Versus buy on {date}: ⁦{amount} EGP⁩ |
