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
