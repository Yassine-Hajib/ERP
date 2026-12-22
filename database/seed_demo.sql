-- =====================================================================
-- seed_demo.sql : petit jeu de demonstration 2026, prudent et idempotent.
--
-- A RELIRE AVANT EXECUTION. A lancer en tant que POS, apres les
-- migrations 01 a 04 (il utilise PAYMENTS et les sequences existantes).
-- On peut le relancer : chaque insertion est protegee par NOT EXISTS
-- sur un code/marqueur unique (codes DEMO-..., remarque 'DEMO-2026'),
-- donc aucun doublon n'est cree.
--
-- Contenu : 3 produits avec prix d'achat ET prix de vente,
-- 1 achat fournisseur, 1 vente client payee en partie, 1 encaissement.
-- Resultat stock attendu : DEMO-001 = 90, DEMO-002 = 45, DEMO-003 = 0.
-- Pour tout retirer ensuite : supprimer les documents avec la remarque
-- 'DEMO-2026' (lignes puis en-tetes), le paiement reference 'DEMO-PAY-1',
-- puis les produits DEMO-% et leurs prix.
-- =====================================================================
SET SERVEROUTPUT ON
SET DEFINE OFF
WHENEVER SQLERROR EXIT SQL.SQLCODE

DECLARE
n NUMBER;
    v_uom NUMBER;
    v_item1 NUMBER;
    v_item2 NUMBER;
    v_item3 NUMBER;
    v_achat NUMBER;
    v_vente NUMBER;
BEGIN
    IF SYS_CONTEXT('USERENV','SESSION_USER') <> 'POS' THEN
        RAISE_APPLICATION_ERROR(-20400, 'Connectez-vous en tant que POS.');
END IF;

    -- Unite existante (la premiere) ; NULL si UOMS est vide.
SELECT MIN(uom_id) INTO v_uom FROM uoms;

-- ---- 1) Trois produits de demonstration ----
INSERT INTO items (item_id, code, name, pack_unit_id, pack_size,
                   standard_unit_id, active, purchase_price, created, modified)
SELECT items_seq.NEXTVAL, 'DEMO-001', 'Produit demo 1', v_uom, 12, v_uom, 1, 4.00,
       SYSTIMESTAMP, SYSTIMESTAMP
FROM dual
WHERE NOT EXISTS (SELECT 1 FROM items WHERE code = 'DEMO-001');

INSERT INTO items (item_id, code, name, pack_unit_id, pack_size,
                   standard_unit_id, active, purchase_price, created, modified)
SELECT items_seq.NEXTVAL, 'DEMO-002', 'Produit demo 2', v_uom, 12, v_uom, 1, 2.50,
       SYSTIMESTAMP, SYSTIMESTAMP
FROM dual
WHERE NOT EXISTS (SELECT 1 FROM items WHERE code = 'DEMO-002');

INSERT INTO items (item_id, code, name, pack_unit_id, pack_size,
                   standard_unit_id, active, purchase_price, created, modified)
SELECT items_seq.NEXTVAL, 'DEMO-003', 'Produit demo 3', v_uom, 1, v_uom, 1, 9.00,
       SYSTIMESTAMP, SYSTIMESTAMP
FROM dual
WHERE NOT EXISTS (SELECT 1 FROM items WHERE code = 'DEMO-003');

SELECT item_id INTO v_item1 FROM items WHERE code = 'DEMO-001';
SELECT item_id INTO v_item2 FROM items WHERE code = 'DEMO-002';
SELECT item_id INTO v_item3 FROM items WHERE code = 'DEMO-003';

-- ---- 2) Prix de vente valides toute la periode de demo ----
INSERT INTO item_prices (item_price_id, item_id, sale_price,
                         effective_from, effective_to, status)
SELECT item_prices_seq.NEXTVAL, v_item1, 7.00,
       DATE '2026-01-01', DATE '2099-12-31', 1
FROM dual
WHERE NOT EXISTS (SELECT 1 FROM item_prices WHERE item_id = v_item1);

INSERT INTO item_prices (item_price_id, item_id, sale_price,
                         effective_from, effective_to, status)
SELECT item_prices_seq.NEXTVAL, v_item2, 5.00,
       DATE '2026-01-01', DATE '2099-12-31', 1
FROM dual
WHERE NOT EXISTS (SELECT 1 FROM item_prices WHERE item_id = v_item2);

INSERT INTO item_prices (item_price_id, item_id, sale_price,
                         effective_from, effective_to, status)
SELECT item_prices_seq.NEXTVAL, v_item3, 15.00,
       DATE '2026-01-01', DATE '2099-12-31', 1
FROM dual
WHERE NOT EXISTS (SELECT 1 FROM item_prices WHERE item_id = v_item3);

-- ---- 3) Un achat fournisseur : 100 x DEMO-001 + 50 x DEMO-002 = 525 ----
SELECT COUNT(*) INTO n FROM purchases WHERE remarks = 'DEMO-2026';
IF n = 0 THEN
        v_achat := purchases_order_id.NEXTVAL;
INSERT INTO purchases (order_id, invoice_date, party_name, total_quantity,
                       total_amount, other_amount, total_payble_amount,
                       total_paid_amount, total_due_amount, remarks, created_on)
VALUES (v_achat, DATE '2026-11-02', 'Fournisseur Demo', 150,
        525, 0, 525, 525, 0, 'DEMO-2026', DATE '2026-11-02');
INSERT INTO purchase_details (order_id, item_id, item_name, location,
                              uom, quantity, price, amount)
VALUES (v_achat, v_item1, 'Produit demo 1', 'Depot', 'PCS', 100, 4.00, 400);
INSERT INTO purchase_details (order_id, item_id, item_name, location,
                              uom, quantity, price, amount)
VALUES (v_achat, v_item2, 'Produit demo 2', 'Depot', 'PCS', 50, 2.50, 125);
DBMS_OUTPUT.PUT_LINE('Achat demo cree : ' || v_achat);
END IF;

    -- ---- 4) Une vente client : 10 x DEMO-001 + 5 x DEMO-002 = 95, paye 60 ----
SELECT COUNT(*) INTO n FROM sales WHERE remarks = 'DEMO-2026';
IF n = 0 THEN
        v_vente := sales_order_id.NEXTVAL;
INSERT INTO sales (order_id, invoice_date, party_name, total_quantity,
                   total_amount, other_amount, total_payble_amount,
                   total_paid_amount, total_due_amount, remarks, created_on,
                   currency, taux)
VALUES (v_vente, DATE '2026-11-15', 'Client Demo', 15,
        95, 0, 95, 60, 35, 'DEMO-2026', DATE '2026-11-15',
        'USD', 1);
INSERT INTO sale_details (order_id, item_id, item_name, location,
                          uom, quantity, price, amount)
VALUES (v_vente, v_item1, 'Produit demo 1', 'Depot', 'PCS', 10, 7.00, 70);
INSERT INTO sale_details (order_id, item_id, item_name, location,
                          uom, quantity, price, amount)
VALUES (v_vente, v_item2, 'Produit demo 2', 'Depot', 'PCS', 5, 5.00, 25);
DBMS_OUTPUT.PUT_LINE('Vente demo creee : ' || v_vente);
ELSE
SELECT order_id INTO v_vente FROM sales WHERE remarks = 'DEMO-2026' AND ROWNUM = 1;
END IF;

    -- ---- 5) L'encaissement partiel correspondant (60 sur 95) ----
INSERT INTO payments (payment_id, direction, sale_id, partner_name, amount,
                      method, paid_at, reference, created_by)
SELECT payments_seq.NEXTVAL, 'ENTREE', v_vente, 'Client Demo', 60,
       'ESPECES', DATE '2026-11-15', 'DEMO-PAY-1', 'demo'
FROM dual
WHERE NOT EXISTS (SELECT 1 FROM payments WHERE reference = 'DEMO-PAY-1');

COMMIT;
DBMS_OUTPUT.PUT_LINE('Seed demo termine (sans doublon si relance).');
END;
/

PROMPT === Controle stock demo : attendu 90 / 45 / 0 ===
SELECT code, name, quantity FROM v_stock WHERE code LIKE 'DEMO-%' ORDER BY code;
