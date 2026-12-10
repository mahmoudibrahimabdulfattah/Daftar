# Trading calculator (approved 10 Dec 2026)

Canvas: https://claude.ai/artifact/SKq5mCuprb756LLh8izBJs. Owner decision: no copy or share of results.

## Owner spec

Feature "حاسبة التداول" (Trading Calculator), entry: Investments → Trading calculator. Reuse design system + shared components.
Goal: real profit/loss of stocks after buy+sell commissions; bidirectional: sell price <-> P/L amount <-> P/L percent.
Inputs: quantity, buy price, sell price, buy commission, sell commission, P/L amount, P/L percent.
Commissions: fixed EGP OR percent of trade value; "other fees" can be added; commission settings saved and reused next time. No hardcoded Thndr fee.
Scenarios: (1) from sell price: 70 sh, buy 138.10, sell 138.80, buy comm 2, sell comm 3 → buy value 9,667; total cost 9,669; sell value 9,716; net sell 9,713; total comm 5; net profit 44; 0.46%. (2) target % (e.g. 2%) → required sell price + EGP profit. (3) target amount (500 EGP) → sell price, %, sell value, net sell. (4) break-even price (target 0) + difference vs buy price. (5) stop-loss: -2% → sell price; sell below buy → loss EGP and %.
Interaction: sell price, P/L amount, P/L % are all editable; editing one updates the other two live; last-edited field is the calculation source (no circular updates). Changing quantity/buy price/commissions recomputes keeping the user's last target (e.g. keep 2%, recompute sell price). No "Calculate" button.
Formulas: BuyValue=Q*Buy; TotalCost=BuyValue+BuyComm+OtherBuyFees; SellValue=Q*Sell; NetSell=SellValue-SellComm-OtherSellFees; NetProfit=NetSell-TotalCost; Pct=NetProfit/TotalCost*100; TargetProfit=TotalCost*Pct/100; fixed sell comm: TargetSell=(TotalCost+Target+SellComm+OtherSell)/Q; percent sell comm: TargetSell=(TotalCost+Target+FixedSellFees)/(Q*(1-rate)). Break-even = target 0. Percent sell commission is on sell value.
UI sections: Trade data (qty, buy, sell); Target profit (amount, %); Commissions & fees (expandable, fixed/% toggle, total shown); Results summary (total cost, sell value, net sell, total commissions, net P/L, P/L %, break-even, target sell price). Green profit / red loss / neutral at break-even. Most prominent: net profit, its %, target sell price, break-even. Also: Reset button, copy trade summary, dark/light, AR/EN RTL/LTR, decimal keyboard.
Technical: commonMain business logic, separate TradingCalculatorEngine, StateFlow + UDF, exact decimals, no intermediate rounding, adjustable price tick size with target sell price rounded UP to the tick to guarantee the target, no divide by zero, empty/invalid handling, negatives only in P/L fields, persist commission settings locally with the existing storage, offline. Unit tests for all cases. Production-ready, no effect on existing features, Android + iOS.

## Design (Astra)

1. **Entry:** Add a `DaftarLedgerRow` immediately below `InvestmentTotal`, above accounts; in the empty state, above the empty-state illustration. Use the Investments icon, trailing directional chevron, and `title`/`entry_hint` below. It opens a standalone calculator without selecting an account.

2. **Phone layout:** Reuse Thndr’s `ShellScreen`, `DaftarTopBar`, scrolling column, 16dp horizontal padding, 12dp gaps, Alexandria/Rubik typography and themed surfaces. Top-to-bottom:
   - Back, title, trailing Reset text button; `intro`.
   - Trade section: quantity, buy price, sell price.
   - Target section: P/L amount, P/L percentage; `linked_help`.
   - Collapsed commissions/settings.
   - Results: Thndr-style result block with **net P/L in `heroAmount`, percentage beside it**; outlined required-sell-price block; break-even block with difference versus buy price; `DaftarCard` ledger breakdown.
   
   All fields use `DaftarTextField`: integer keyboard for quantity; decimal otherwise. P/L fields additionally provide a 48dp `±` sign button because decimal keyboards may omit minus. Stack fields; labels/placeholders/helpers are below. Desktop ≥600dp retains this single column, centered at `DesktopWidths.Editor` (560dp), with keyboard traversal.

   **Linked fields:** Last edited—not focused—becomes the source. Give it a persistent `primary` outline and “Target” badge; other two retain normal editable styling and “Calculated” badges. Preserve source text/caret through recalculation. Initial source: sell price. Quantity, fees and buy-price changes retain the target. No Calculate button. After tick rounding, show achieved results separately from the unchanged requested target.

3. **Fees:** Expandable `DaftarCard`, 48dp header, total fees visible when collapsed; unavailable totals show “—”. Buy/sell commissions each use `DaftarSegmentedControl` for fixed EGP/percentage, followed by a decimal field. Percentages apply to that side’s gross value. Minimum additional fees: **one optional fixed-EGP field per side**, blank means zero. Defaults: zero, no broker preset. Switching mode resets that fee to zero. Automatically persist valid fee settings and tick size as non-sensitive preferences; never persist trade inputs/results.

4. **Tick:** Place last inside the expansion. Default **0.01 EGP**, editable. EGX uses **0.001 below EGP 2; 0.01 at EGP 2 or above**, according to [EFG Hermes’ trading guide](https://tg.efghermes.com/Market/GetById/1103). Round required and break-even prices upward; never alter entered sell prices. Recompute achieved P/L from rounded prices. Keep exact intermediate arithmetic; display prices at tick precision and money/percentages to two decimals.

5. **Security decision: drop copy and sharing.** Hypothetical inputs can reproduce actual balances; the recovery-key exception does not authorize another export path. No confirmation dialog for an absent action; `privacy` below is the AR/EN decision confirmation, shown beneath results. Match Thndr: values-hidden does **not** mask calculator inputs/results, and opening it never reveals holdings. Retain capture protection and locking; discard trade state on exit, with no logging.

6. **States:** Reset clears trade/target fields immediately, retaining settings. Empty/incomplete input shows dashes, never stale results. Validate on blur; show impossible calculations immediately. Quantity must be a positive integer; prices/tick positive; fees nonnegative; rates below 100%; target percentage above −100%, target loss amount below total cost. These target limits must not suppress a genuinely calculated larger loss. Use `primary/soft` for profit, `error/errorSoft` for loss, `muted/surface` for zero, always with sign and label. Required-price/break-even highlights use olive, not gold.

7. **String table:** Keys below are exhaustive new copy; reuse Back. Blank placeholders except the examples shown. Arabic dynamic numeric/unit runs use LTR isolates, including `{value}`.

| Key | AR | EN |
|---|---|---|
| title | حاسبة التداول | Trading calculator |
| entry_hint | احسب الربح بعد الرسوم | Calculate profit after fees |
| intro | حساب افتراضي؛ لا تُحفظ الصفقة. | Hypothetical calculation; trade not saved. |
| trade | بيانات الصفقة | Trade details |
| quantity | عدد الأسهم | Shares |
| buy | سعر شراء السهم | Buy price per share |
| sell | سعر بيع السهم | Sell price per share |
| target_section | الربح أو الخسارة المستهدفة | Target profit or loss |
| pl_amount | مبلغ الربح أو الخسارة | P/L amount |
| pl_percent | نسبة الربح أو الخسارة | P/L percentage |
| target | الهدف | Target |
| calculated | محسوب | Calculated |
| linked_help | عدّل أي قيمة لحساب الباقي. | Edit any value to calculate the others. |
| sign | تغيير الإشارة | Change sign |
| fees | العمولات والإعدادات | Fees and settings |
| buy_fee | عمولة الشراء | Buy commission |
| sell_fee | عمولة البيع | Sell commission |
| fixed | مبلغ ثابت | Fixed amount |
| percent | نسبة مئوية | Percentage |
| other_buy | رسوم شراء أخرى (اختياري) | Other buy fees (optional) |
| other_sell | رسوم بيع أخرى (اختياري) | Other sell fees (optional) |
| saved_help | تُحفظ الإعدادات تلقائيًا. | Settings save automatically. |
| tick | خطوة السعر | Price tick |
| rounding | نقرّب السعر المطلوب والتعادل لأعلى لأقرب خطوة. | Required and break-even prices round up to the next tick. |
| results | النتائج | Results |
| profit | صافي الربح | Net profit |
| loss | صافي الخسارة | Net loss |
| even | تعادل | Break-even |
| required_sell | سعر البيع المطلوب | Required sell price |
| break_even | سعر التعادل بعد الرسوم | Break-even price after fees |
| difference | الفرق عن سعر الشراء | Difference versus buy price |
| achieved | النتيجة بالسعر المقرّب | Result at rounded price |
| cost | إجمالي تكلفة الشراء | Total purchase cost |
| sell_value | قيمة البيع | Sale value |
| net_sell | صافي البيع | Net sale proceeds |
| total_fees | إجمالي الرسوم | Total fees |
| reset | مسح الحساب | Reset calculation |
| privacy | لخصوصيتك، لا يتيح «دفتر» نسخ النتائج أو مشاركتها. | For your privacy, Daftar disables copying and sharing results. |
| egp | ج.م | EGP |
| example | مثلًا ⁦{value}⁩ | e.g. {value} |
| quantity_error | أدخل عددًا صحيحًا موجبًا. | Enter a positive whole number. |
| positive_error | أدخل قيمة أكبر من ⁦0⁩. | Enter a value above 0. |
| fee_error | الرسوم لا تكون سالبة. | Fees cannot be negative. |
| rate_error | النسبة من ⁦0%⁩ إلى أقل من ⁦100%⁩. | Rate must be 0% to below 100%. |
| target_error | الخسارة المستهدفة أقل من ⁦100%⁩ من التكلفة. | Target loss must be below 100% of cost. |
| number_error | أدخل رقمًا صالحًا. | Enter a valid number. |
| save_error | تعذّر حفظ الإعدادات. | Couldn’t save settings. |

## v2: third-party fees and settlement (owner request, 10 Dec 2026)

Improve the existing Trading calculator (feature/investments, TradingCalculator in core:domain) for EGX stock trading.
1. Keep quantity, buy price, sell price. Add settlement type segmented control: T+0 (buy+sell same session), T+1 (sell next session), T+2 (sell after 2+ sessions). Default T+2. Explain each choice.
2. Replace the current commission field with two sections:
   a) Brokerage fees (عمولة تطبيق التداول): buy and sell, manual EGP, default 0 (some users have free-trade subscriptions).
   b) Third-party fees (رسوم الطرف الثالث): buy and sell, computed automatically from order value and settlement type, user may override manually.
3. Rules (Thndr help center https://support.thndr.app/en/articles/638558-thndr-order-fees), each on each order value independently:
   EGX 0.01% min 0 max 5,000; MCDR 0.01% min 0 max 5,000; FRA 0.005% min 1 max 250; Risk insurance 0.005% min 0 max 5,000; Stamp duty T+0 0.025% no cap; Stamp duty T+1/T+2 0.05% no cap.
4. calculateThirdPartyFees(orderValue, settlementType): orderValue 0 -> 0. Else EGX=min(v*0.0001,5000), MCDR=min(v*0.0001,5000), FRA=(v*0.00005).coerceIn(1,250), Risk=min(v*0.00005,5000), Stamp=v*rate (T+0 0.00025, T+1/T+2 0.0005). Sum. Called twice: buy value and sale value. T+0: final cost after the stamp-duty difference refund on quantity sold same session (i.e. T+0 rate). Assume one execution per order (FRA is per partial execution in reality).
5. Third-party fees: Automatic mode (recompute on quantity/buy/sell/settlement change) and Manual override per side independently: small "edited manually" indicator, never overwritten on recompute, a button to return to automatic, warn the user when trade data changes while a manual value is still used. Keep automatic and manual values separately in UI state.
6. TotalBuyFees=BuyBrokerage+BuyThirdParty; TotalSellFees=SellBrokerage+SellThirdParty; TotalFees; TotalPurchaseCost=PurchaseValue+TotalBuyFees; NetSaleProceeds=SaleValue-TotalSellFees; GrossProfit=SaleValue-PurchaseValue; NetProfit=NetSaleProceeds-TotalPurchaseCost; NetProfitPct=NetProfit/TotalPurchaseCost*100.
7. Results: purchase value; total purchase cost incl. fees; sale value; net sale proceeds; total brokerage; total third-party; total fees; gross profit; net P/L EGP; net P/L %. Green profit, red loss. A bottom sheet with the third-party fee breakdown and the bodies receiving them.
8. Check example: 100 shares, buy 50, sell 60, T+2, brokerage 0/0 -> purchase 5,000; sale 6,000; TP buy 4.75; TP sell 5.50; total fees 10.25; cost 5,004.75; net sale 5,994.50; net profit 989.75; 19.78%.
9. Technical: inspect current implementation; keep architecture/design system; logic in commonMain pure functions; exact decimals; display 2 decimals; rules in a TradingFeeConfig (not scattered); no negatives, empty and divide-by-zero handled; unit tests for every settlement type, min/max caps, manual override, profit and loss; AR/RTL, dark/light; no effect on other features.
Note under the calculator: «الرسوم المحسوبة تقديرية وفقًا لرسوم التداول المنشورة، وقد تختلف عن الرسوم الفعلية بسبب تعدد عمليات التنفيذ أو تحديث اللوائح. يمكنك تعديلها يدويًا».
The owner also attached a reference screenshot (dark mode): quantity field; buy and sell price side by side; "نوع التداول" T+0 T+1 T+2 segmented; section "عمولة تطبيق التداول" with buy/sell EGP fields side by side; section "رسوم الطرف الثالث" with a trailing "حساب تلقائي" label, buy/sell fields side by side (12.73 / 13.94), helper "يمكنك تعديل الرسوم المحسوبة تلقائيًا."; then "إجمالي تكلفة الشراء 15,652.73 ج.م".

Rules checked against Thndr's page (dated 18 Aug 2026): identical, including its worked example (5,000 EGP buy -> 4.75 EGP). FRA is per execution; the others per order.

### Design delta (Astra)

1. **Replace the collapsed fees card** with two always-visible cards: brokerage, then third-party fees. Each contains equal-width Buy/Sell EGP fields, side by side on phones: buy right in Arabic, left in English. Stack only when enlarged text cannot fit. Brokerage defaults to 0/0; remove percentage switches and “other fees.”

   Sequence: quantity → paired prices → settlement → brokerage → third-party → linked targets → collapsed tick setting → results. Settlement defaults to T+2; order T+0→T+1→T+2 follows reading direction, with LTR-isolated tokens. Show the selected explanation immediately below.

2. **Independent field states:** each third-party field shows Automatic or Edited manually beneath its label. Editing activates its override; focusing does not. Manual fields expose “Return to automatic” beneath them. Keep automatic estimates separately. After quantity, price, settlement, or target-driven price changes, show the persistent warning below each manual field. Clear it after manual revision or returning to automatic; never overwrite the override.

3. **Breakdown:** “Third-party fee breakdown” below the fields opens a scrollable bottom sheet; the results’ third-party row opens it too. Five stacked recipient rows, each with paired Buy/Sell amounts; automatic subtotal follows. For overrides, additionally show the amount used per side and the manual-breakdown explanation—never distribute an override among bodies. Include the single-execution assumption and T+0 refund explanation. Recipient terminology follows [Thndr](https://support.thndr.app/en/articles/638558-thndr-order-fees), [MCDR](https://www.mcsd.com.eg/ar), and the [Investor Protection Fund](https://ipf.eg/).

4. **Keep targets, break-even and tick.** Agree; preserve last-edited-source behavior and achieved-versus-requested results. The shipped solver needs adaptation for capped/minimum fees. Round solved prices upward; respect manual totals.

5. **Ledger order:** purchase value → total purchase cost → sale value → net sale → total brokerage → total third-party → total fees → gross profit → net P/L → %. Keep the existing hero and price highlights above it. Profit green, loss red, zero neutral; retain signs. Place the owner’s note below results.

6. **Persist** valid brokerage buy/sell, settlement and tick. Never persist manual overrides. Reset clears trade, targets and overrides, retaining those settings.

7. **Strings:** `trading_` prefix omitted; reuse unchanged strings, units and Close. Numeric runs use LTR isolates.

| Key | AR | EN |
|---|---|---|
| settlement | نوع التداول | Settlement type |
| t0_help | شراء وبيع في الجلسة نفسها. | Buy and sell in the same session. |
| t1_help | البيع في الجلسة التالية للشراء. | Sell in the next session. |
| t2_help | البيع بعد جلستين أو أكثر من الشراء. | Sell two or more sessions later. |
| brokerage | عمولة تطبيق التداول | Brokerage fees |
| third_party | رسوم الطرف الثالث | Third-party fees |
| side_buy | شراء | Buy |
| side_sell | بيع | Sell |
| automatic | حساب تلقائي | Automatic |
| manual | معدّل يدويًا | Edited manually |
| automatic_help | يمكنك تعديل الرسوم المحسوبة تلقائيًا. | You can edit automatically calculated fees. |
| restore_auto | العودة للحساب التلقائي | Return to automatic |
| manual_warning | تغيّرت بيانات الصفقة؛ ما زالت الرسوم اليدوية مستخدمة. راجعها أو عُد للحساب التلقائي. | Trade details changed; manual fees still apply. Review them or return to automatic. |
| breakdown | تفاصيل رسوم الطرف الثالث | Third-party fee breakdown |
| automatic_total | الإجمالي التلقائي | Automatic total |
| applied_total | المبلغ المستخدم | Amount used |
| manual_breakdown | التفاصيل للتقدير التلقائي؛ المبلغ اليدوي غير موزّع على الجهات. | Breakdown shows the automatic estimate; manual amounts are not allocated to recipients. |
| egx | البورصة المصرية | Egyptian Exchange |
| mcdr | مصر للمقاصة والإيداع والقيد المركزي | Misr for Central Clearing, Depository and Registry |
| fra | الهيئة العامة للرقابة المالية | Financial Regulatory Authority |
| risk | تأمين المخاطر — صندوق حماية المستثمر | Risk insurance — Investor Protection Fund |
| stamp | ضريبة الدمغة — مصلحة الضرائب المصرية | Stamp duty — Egyptian Tax Authority |
| execution_help | نفترض تنفيذًا واحدًا لكل أمر. | Assumes one execution per order. |
| refund_help | رسوم ⁦T+0⁩ بعد ردّ فرق الدمغة للكمية المباعة في الجلسة نفسها. | T+0 fees include the stamp-duty refund for shares sold that session. |
| purchase_value | قيمة الشراء | Purchase value |
| cost | إجمالي تكلفة الشراء شامل الرسوم | Total purchase cost including fees |
| total_brokerage | إجمالي عمولة التداول | Total brokerage |
| total_third_party | إجمالي رسوم الطرف الثالث | Total third-party fees |
| gross_profit | الربح قبل الرسوم | Gross profit |
| saved_help | تُحفظ العمولة ونوع التداول وخطوة السعر تلقائيًا. | Brokerage, settlement and tick save automatically. |
| estimate_note | الرسوم المحسوبة تقديرية وفقًا لرسوم التداول المنشورة، وقد تختلف عن الرسوم الفعلية بسبب تعدد عمليات التنفيذ أو تحديث اللوائح. يمكنك تعديلها يدويًا | Calculated fees are estimates based on published trading fees. Actual fees may differ due to multiple executions or regulatory updates. You can edit them manually. |
