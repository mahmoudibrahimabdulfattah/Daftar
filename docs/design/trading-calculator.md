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
