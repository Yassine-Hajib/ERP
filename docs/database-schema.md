# Database schema and shared rules

Owner of this document: Yassine (data, products, stock).
Source: `database/STOREPOS.DMP` (classic Oracle export, user `POS`). Full DDL: `database/schema.sql`.

## 1. How to get the database running (every team member, once)

1. Install Oracle (XE 21c or 19c). The dump header says `EXPORT:V19.00.00`, so the `imp` tool must be version 19 or newer. The `imp` of Oracle 11g XE cannot read it.
2. Create the user and import (adapt the service name; XE 21c uses `XEPDB1`):
   ```sql
   -- as SYSTEM
   CREATE USER pos IDENTIFIED BY <your_password> QUOTA UNLIMITED ON users;
   GRANT CONNECT, RESOURCE, CREATE VIEW TO pos;
   ```
   ```bash
   imp system/<system_password>@//localhost:1521/XEPDB1 file=database/STOREPOS.DMP fromuser=POS touser=POS log=import.log
   ```
3. Run **PART B** of `database/schema.sql` as user `pos` (primary keys, foreign keys, `ACTIVE`, `PURCHASE_PRICE`, sequences, `APP_USERS`, `V_STOCK`).
4. Copy `config/db.properties.example` to `config/db.properties` and put your own URL, user and password. This file is never committed.
5. Run `database.DbConnectionTest`. Expected: `Connection OK` and 12 tables (13 after `APP_USERS` is created).

## 2. Tables

The original schema was kept so the existing controllers work without rewriting.

| Table | Columns | Role |
|---|---|---|
| `ITEMS` | `ITEM_ID`, `CODE`, `NAME`, `PACK_UNIT_ID`, `PACK_SIZE`, `STANDARD_UNIT_ID`, `CREATED`, `MODIFIED`, **`ACTIVE`**, **`PURCHASE_PRICE`** | Product catalogue. `CODE` is the barcode / product code. |
| `ITEM_PRICES` | `ITEM_PRICE_ID`, `ITEM_ID`, `SALE_PRICE`, `EFFECTIVE_FROM`, `EFFECTIVE_TO`, `STATUS` | Sale price history. The current price is the row where today is between `EFFECTIVE_FROM` and `EFFECTIVE_TO`. |
| `UOMS` | `UOM_ID`, `NAME`, `CREATED`, `MODIFIED` | Units of measure (62 rows). |
| `CUSTOMERS` | `CUSTOMER_ID`, `NAME`, `MODIFIED`, `CREATED` | Customers. |
| `PURCHASES` / `SALES` / `PURCHASE_RETURNS` / `SALE_RETURNS` | `ORDER_ID`, `INVOICE_DATE`, `PARTY_ID`, `PARTY_NAME`, `PARTY_CONTACT`, `TOTAL_QUANTITY`, `TOTAL_AMOUNT`, `OTHER_AMOUNT`, `TOTAL_PAYBLE_AMOUNT`, `TOTAL_PAID_AMOUNT`, `TOTAL_DUE_AMOUNT`, `REMARKS`, `CREATED_ON` (`SALES` also has `CURRENCY`, `TAUX`) | Transaction headers. |
| `PURCHASE_DETAILS` / `SALE_DETAILS` / `PURCHASE_RETURN_DETAILS` / `SALE_RETURN_DETAILS` | `ORDER_ID`, `ITEM_ID`, `ITEM_NAME`, `LOCATION`, `UOM`, `QUANTITY`, `PRICE`, `AMOUNT` | Transaction lines. |
| `APP_USERS` (new) | `USER_ID`, `USERNAME` (unique), `PASSWORD_HASH`, `ROLE`, `ACTIVE`, `CREATED` | Authentication (task Y06). |

Bold columns are additions. Name differences with the cahier des charges: "designation" is `ITEMS.NAME`; "prix de vente" is in `ITEM_PRICES`; there is no separate barcode column, `CODE` serves for both.

### Relationships (added in schema.sql part B)

```
UOMS 1---* ITEMS (pack_unit_id, standard_unit_id)
ITEMS 1---* ITEM_PRICES
PURCHASES 1---* PURCHASE_DETAILS *---1 ITEMS
SALES 1---* SALE_DETAILS *---1 ITEMS
PURCHASE_RETURNS 1---* PURCHASE_RETURN_DETAILS *---1 ITEMS
SALE_RETURNS 1---* SALE_RETURN_DETAILS *---1 ITEMS
```

The foreign keys use `ENABLE NOVALIDATE`: old dump rows are not checked (the dump has orphan lines), every new row is.

### Sequences

| Sequence | Used for |
|---|---|
| `SALES_ORDER_ID`, `PURCHASES_ORDER_ID`, `SALE_RETURNS_ORDER_ID`, `PURCHASE_RETURNS_ORDER_ID` | `ORDER_ID` of each header (as in the original controllers) |
| `ITEMS_SEQ` (new) | `ITEMS.ITEM_ID` |
| `ITEM_PRICES_SEQ` (new) | `ITEM_PRICES.ITEM_PRICE_ID` |
| `APP_USERS_SEQ` (new) | `APP_USERS.USER_ID` |

## 3. Connection

```java
Connection con = DbConnection.getDatabaseConnection().getConnection();
if (con == null) { /* show "cannot connect", do not continue */ }
```

The API is the same as the original. Credentials come from `config/db.properties`. `getConnection()` returns `null` if the database is unreachable, and reconnects automatically if the connection was lost. It is one shared connection for the whole application.

## 4. Stock rule (decision for the whole team)

The original schema has **no stock quantity**. Stock is **computed** by the view `V_STOCK`:

```
stock = purchases - sales - purchase returns + sales returns
```

| Operation | Effect |
|---|---|
| Purchase line | + quantity |
| Sale line | - quantity |
| Purchase return line (supplier) | - quantity |
| Sale return line (customer) | + quantity |

Because stock is derived, editing or cancelling a transaction automatically corrects it. Nobody updates a stock column.

Read the stock of one product:
```sql
SELECT quantity FROM v_stock WHERE item_id = ?
```

**Rule for sales and purchase-return screens (no negative stock):** inside the transaction, lock the product row, then check the stock, then insert the lines.
```sql
SELECT item_id FROM items WHERE item_id = ? FOR UPDATE   -- serialises concurrent sales of the same product
SELECT quantity FROM v_stock WHERE item_id = ?           -- refuse if quantity < requested
```
For an edit, remember the old lines of that same order are still counted: add them back before comparing.

Open points: (a) `QUANTITY` on the lines may be in pack units or standard units (column `UOM`): to be confirmed on the imported data; (b) the original has no "resellable" state for customer returns, so all customer returns currently add to stock.

## 5. Transaction rule (decision for the whole team)

A transaction means all steps succeed or none do. Because the application shares one connection, always restore the auto-commit mode.

```java
Connection con = DbConnection.getDatabaseConnection().getConnection();
boolean previous = con.getAutoCommit();
try {
    con.setAutoCommit(false);
    // 1. lock products + check stock
    // 2. insert header
    // 3. insert lines
    con.commit();
} catch (SQLException | RuntimeException ex) {
    con.rollback();
    throw ex;               // or show an error message
} finally {
    con.setAutoCommit(previous);
}
```

Also required for everyone: `PreparedStatement` with `?` placeholders only, never string concatenation of user input into SQL. (The original sales and purchase controllers concatenate values into their INSERT statements: they must be rewritten.)

## 6. Products: Java API (`model.ProductDao`)

| Method | Purpose |
|---|---|
| `search(con, text, includeInactive)` | Search by code or name; returns `List<Product>` with current sale price. |
| `insert(con, product)` | New product (+ first sale price). Returns the new id. Throws `DuplicateCodeException` if the code exists. |
| `update(con, product)` | Edit; a changed sale price closes the old price row and opens a new one. |
| `setActive(con, itemId, boolean)` | Deactivate or reactivate. |
| `deleteIfUnused(con, itemId)` | Deletes only if never used; returns `false` otherwise. |
| `isUsed(con, itemId)` | True if the product is in any purchase, sale or return line. |
| `listUoms(con)` | Units for combo boxes. |

`model.Item` is the cart-line class of the purchase and sales screens and is unchanged.

**For the sales and purchases teammates:** inactive products must not be offered. In the item queries of the Add/Edit sales and purchase controllers, add `and a.active = 1` to the `where` clause. A product also needs an open `ITEM_PRICES` row to appear in the sales search, because those queries join on it.