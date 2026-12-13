-- =====================================================================
-- ERP / Store POS  -  Oracle schema  (owner: POS)
-- Source: database/STOREPOS.DMP (classic export, user POS, 12 tables)
-- The DDL in PART A was read from the dump itself (storage clauses removed).
-- Run with SQL*Plus / SQL Developer connected as the application user:
--     sqlplus pos/<password>@//localhost:1521/XEPDB1 @database/schema.sql
-- =====================================================================

-- =====================================================================
-- PART A  -  ORIGINAL SCHEMA (same tables the Java code already uses)
-- Only needed to build an EMPTY database. If you import the dump with
-- imp, the tables, data and sequences already exist: SKIP PART A.
-- =====================================================================

CREATE TABLE customers (
                           customer_id NUMBER, name VARCHAR2(100),
                           modified TIMESTAMP(6), created TIMESTAMP(6));

CREATE TABLE uoms (
                      uom_id NUMBER, name VARCHAR2(60),
                      created TIMESTAMP(6), modified TIMESTAMP(6));

CREATE TABLE items (
                       item_id NUMBER, code VARCHAR2(60), name VARCHAR2(100),
                       pack_unit_id NUMBER, pack_size NUMBER(8,0), standard_unit_id NUMBER,
                       created TIMESTAMP(6), modified TIMESTAMP(6));

CREATE TABLE item_prices (
                             item_price_id NUMBER, item_id NUMBER, sale_price NUMBER,
                             effective_from DATE, effective_to DATE, status NUMBER(1,0));

CREATE TABLE purchases (
                           order_id NUMBER, invoice_date DATE, party_id NUMBER, party_name VARCHAR2(120),
                           party_contact VARCHAR2(40), total_quantity NUMBER, total_amount NUMBER,
                           other_amount NUMBER, total_payble_amount NUMBER, total_paid_amount NUMBER,
                           total_due_amount NUMBER, remarks VARCHAR2(1200), created_on DATE);

CREATE TABLE purchase_details (
                                  order_id NUMBER, item_id NUMBER, item_name VARCHAR2(160), location VARCHAR2(40),
                                  uom VARCHAR2(20), quantity NUMBER, price NUMBER, amount NUMBER);

CREATE TABLE purchase_returns (
                                  order_id NUMBER, invoice_date DATE DEFAULT SYSDATE, party_id NUMBER, party_name VARCHAR2(120),
                                  party_contact VARCHAR2(40), total_quantity NUMBER, total_amount NUMBER,
                                  other_amount NUMBER, total_payble_amount NUMBER, total_paid_amount NUMBER,
                                  total_due_amount NUMBER, remarks VARCHAR2(1200), created_on DATE);

CREATE TABLE purchase_return_details (
                                         order_id NUMBER, item_id NUMBER, item_name VARCHAR2(160), location VARCHAR2(40),
                                         uom VARCHAR2(20), quantity NUMBER, price NUMBER, amount NUMBER);

CREATE TABLE sales (
                       order_id NUMBER, invoice_date DATE DEFAULT SYSDATE, party_id NUMBER, party_name VARCHAR2(120),
                       party_contact VARCHAR2(40), total_quantity NUMBER, total_amount NUMBER,
                       other_amount NUMBER, total_payble_amount NUMBER, total_paid_amount NUMBER,
                       total_due_amount NUMBER, remarks VARCHAR2(1200), created_on DATE DEFAULT SYSDATE,
                       currency VARCHAR2(10), taux NUMBER(15,2));

CREATE TABLE sale_details (
                              order_id NUMBER, item_id NUMBER, item_name VARCHAR2(160), location VARCHAR2(40),
                              uom VARCHAR2(20), quantity NUMBER, price NUMBER, amount NUMBER);

CREATE TABLE sale_returns (
                              order_id NUMBER, invoice_date DATE DEFAULT SYSDATE, party_id NUMBER, party_name VARCHAR2(120),
                              party_contact VARCHAR2(40), total_quantity NUMBER, total_amount NUMBER,
                              other_amount NUMBER, total_payble_amount NUMBER, total_paid_amount NUMBER,
                              total_due_amount NUMBER, remarks VARCHAR2(1200), created_on DATE);

CREATE TABLE sale_return_details (
                                     order_id NUMBER, item_id NUMBER, item_name VARCHAR2(160), location VARCHAR2(40),
                                     uom VARCHAR2(20), quantity NUMBER, price NUMBER, amount NUMBER);

-- Sequences used by the original controllers (values = state at export time)
CREATE SEQUENCE sales_order_id            START WITH 161  INCREMENT BY 1 CACHE 20;
CREATE SEQUENCE purchases_order_id        START WITH 61   INCREMENT BY 1 CACHE 20;
CREATE SEQUENCE sale_returns_order_id     START WITH 21   INCREMENT BY 1 CACHE 20;
CREATE SEQUENCE purchase_returns_order_id START WITH 21   INCREMENT BY 1 CACHE 20;
CREATE SEQUENCE pos_sequence              MINVALUE 1000 START WITH 1466 INCREMENT BY 1 CACHE 20;
CREATE SEQUENCE pos_details_sequence      MINVALUE 1000 START WITH 1020 INCREMENT BY 1 CACHE 20;
CREATE SEQUENCE seq_purchase              MINVALUE 1000 START WITH 1000 INCREMENT BY 1 CACHE 20;



-- ---- B1. Primary keys ----
ALTER TABLE uoms             ADD CONSTRAINT pk_uoms             PRIMARY KEY (uom_id);
ALTER TABLE items            ADD CONSTRAINT pk_items            PRIMARY KEY (item_id);
ALTER TABLE item_prices      ADD CONSTRAINT pk_item_prices      PRIMARY KEY (item_price_id);
ALTER TABLE customers        ADD CONSTRAINT pk_customers        PRIMARY KEY (customer_id);
ALTER TABLE purchases        ADD CONSTRAINT pk_purchases        PRIMARY KEY (order_id);
ALTER TABLE sales            ADD CONSTRAINT pk_sales            PRIMARY KEY (order_id);
ALTER TABLE purchase_returns ADD CONSTRAINT pk_purchase_returns PRIMARY KEY (order_id);
ALTER TABLE sale_returns     ADD CONSTRAINT pk_sale_returns     PRIMARY KEY (order_id);

-- ---- B2. Unique product code (rule RG01 / test "code unique") ----
ALTER TABLE items ADD CONSTRAINT uq_items_code UNIQUE (code);

-- ---- B3. Foreign keys ----

ALTER TABLE items        ADD CONSTRAINT fk_items_pack_uom FOREIGN KEY (pack_unit_id)     REFERENCES uoms(uom_id)  ENABLE NOVALIDATE;
ALTER TABLE items        ADD CONSTRAINT fk_items_std_uom  FOREIGN KEY (standard_unit_id) REFERENCES uoms(uom_id)  ENABLE NOVALIDATE;
ALTER TABLE item_prices  ADD CONSTRAINT fk_prices_item    FOREIGN KEY (item_id)          REFERENCES items(item_id) ENABLE NOVALIDATE;

ALTER TABLE purchase_details        ADD CONSTRAINT fk_pd_order  FOREIGN KEY (order_id) REFERENCES purchases(order_id)        ENABLE NOVALIDATE;
ALTER TABLE purchase_details        ADD CONSTRAINT fk_pd_item   FOREIGN KEY (item_id)  REFERENCES items(item_id)             ENABLE NOVALIDATE;
ALTER TABLE sale_details            ADD CONSTRAINT fk_sd_order  FOREIGN KEY (order_id) REFERENCES sales(order_id)            ENABLE NOVALIDATE;
ALTER TABLE sale_details            ADD CONSTRAINT fk_sd_item   FOREIGN KEY (item_id)  REFERENCES items(item_id)             ENABLE NOVALIDATE;
ALTER TABLE purchase_return_details ADD CONSTRAINT fk_prd_order FOREIGN KEY (order_id) REFERENCES purchase_returns(order_id) ENABLE NOVALIDATE;
ALTER TABLE purchase_return_details ADD CONSTRAINT fk_prd_item  FOREIGN KEY (item_id)  REFERENCES items(item_id)             ENABLE NOVALIDATE;
ALTER TABLE sale_return_details     ADD CONSTRAINT fk_srd_order FOREIGN KEY (order_id) REFERENCES sale_returns(order_id)     ENABLE NOVALIDATE;
ALTER TABLE sale_return_details     ADD CONSTRAINT fk_srd_item  FOREIGN KEY (item_id)  REFERENCES items(item_id)             ENABLE NOVALIDATE;

-- ---- B4. Product columns required by BF03 ----
ALTER TABLE items ADD (active NUMBER(1) DEFAULT 1 NOT NULL);
ALTER TABLE items ADD CONSTRAINT ck_items_active CHECK (active IN (0,1));
-- reference purchase price (the original only stores prices on purchase lines)
ALTER TABLE items ADD (purchase_price NUMBER(15,2));
ALTER TABLE items ADD CONSTRAINT ck_items_pprice CHECK (purchase_price IS NULL OR purchase_price >= 0);

-- ---- B5. Sequence for new products (the original had none for ITEMS) ----
DECLARE
v NUMBER;
BEGIN
SELECT NVL(MAX(item_id), 0) + 1 INTO v FROM items;
EXECUTE IMMEDIATE 'CREATE SEQUENCE items_seq START WITH ' || v || ' INCREMENT BY 1 NOCACHE';
SELECT NVL(MAX(item_price_id), 0) + 1 INTO v FROM item_prices;
EXECUTE IMMEDIATE 'CREATE SEQUENCE item_prices_seq START WITH ' || v || ' INCREMENT BY 1 NOCACHE';
END;
/

-- ---- B6. Users table for authentication (Y06) ----
CREATE TABLE app_users (
                           user_id       NUMBER        NOT NULL,
                           username      VARCHAR2(60)  NOT NULL,
                           password_hash VARCHAR2(200) NOT NULL,   -- BCrypt hash, NEVER the plain password
                           role          VARCHAR2(20)  DEFAULT 'ADMIN' NOT NULL,
                           active        NUMBER(1)     DEFAULT 1 NOT NULL,
                           created       TIMESTAMP     DEFAULT SYSTIMESTAMP,
                           CONSTRAINT pk_app_users PRIMARY KEY (user_id),
                           CONSTRAINT uq_app_users_username UNIQUE (username),
                           CONSTRAINT ck_app_users_role CHECK (role IN ('ADMIN','CASHIER','STOCK')),
                           CONSTRAINT ck_app_users_active CHECK (active IN (0,1))
);
CREATE SEQUENCE app_users_seq START WITH 1 INCREMENT BY 1 NOCACHE;

-- ---- B7. Stock = computed from the 4 movement tables (BF08) ----
CREATE OR REPLACE VIEW v_stock AS
SELECT i.item_id,
       i.code,
       i.name,
       i.active,
       NVL(p.q, 0) - NVL(s.q, 0) - NVL(pr.q, 0) + NVL(sr.q, 0) AS quantity
FROM   items i
           LEFT JOIN (SELECT item_id, SUM(quantity) q FROM purchase_details        GROUP BY item_id) p  ON p.item_id  = i.item_id
           LEFT JOIN (SELECT item_id, SUM(quantity) q FROM sale_details            GROUP BY item_id) s  ON s.item_id  = i.item_id
           LEFT JOIN (SELECT item_id, SUM(quantity) q FROM purchase_return_details GROUP BY item_id) pr ON pr.item_id = i.item_id
           LEFT JOIN (SELECT item_id, SUM(quantity) q FROM sale_return_details     GROUP BY item_id) sr ON sr.item_id = i.item_id;

-- Business rules enforced at DB level (RG03: quantities > 0, prices >= 0) are NOT added to the
