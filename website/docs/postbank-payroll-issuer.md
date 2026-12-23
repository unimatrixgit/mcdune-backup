# P&O virtual issuer

The fixed sys_payroll_po account issues payroll and may carry a negative bookkeeping balance; the treasury view labels it as an unlimited virtual issuer. Ordinary customer and treasury accounts retain all funding checks. Each salary posts exactly two balanced ledger orders: net to the staff member and contributions plus income tax to I.D. Taxes. No bank treasury funding leg is used.

The historical November 2026 payroll was incorrectly funded from the Website Bank Treasury. correct-payroll-funding.mjs previews by default and, with --apply, restores only posted employer-funding orders for the exact requested period, using a deterministic correction ID and locked accounts. Original orders and payslips remain unchanged. It does not run payroll or pay salaries or taxes again. Repeated calls return the posted correction without adding another payment.
