# Books of accounts

Cash basis with a ledger of dues. Each entry belongs to a book (personal, a shop, ...).

| kind | cash | counts as | dues |
|---|---|---|---|
| income | in | income | |
| expense | out | expense | |
| lend | out | | the person owes the user (receivable) |
| borrow | in | | the user owes the person (payable) |
| collect | in | | receivable goes down |
| repay | out | | payable goes down |
| credit_sale | none | income | receivable goes up |
| credit_purchase | none | expense | payable goes up |

* Closing cash = opening cash + all cash in - all cash out (entries of earlier months only carry the opening balance).
* Profit = income - expense. Loans and their repayment never change profit.
* The monthly screen and the reports are produced by `Ledger.statement(book, entries, from, to)`; the unit tests in `LedgerTest` use a whole shop day as the example.
* Reports: `FinanceReports.generate` writes the PDF (drawn with Android's PdfDocument, page count known after a first pass) and the Excel file into the Documents tab.
