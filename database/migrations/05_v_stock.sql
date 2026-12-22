-- ============================================================
-- 05_v_stock.sql  (Yassine)
-- Cree ou repare la vue V_STOCK utilisee par l'ecran Stock
-- et par le controle de stock des ventes / retours.
--
-- A lancer connecte avec l'utilisateur POS, dans SQL Developer
-- ou SQL*Plus, puis cliquer "Actualiser" dans l'ecran Stock.
-- Ce script peut etre relance sans danger.
-- ============================================================

-- 1) Colonnes ACTIVE et PURCHASE_PRICE sur ITEMS, si elles manquent.
DECLARE
n NUMBER;
BEGIN
SELECT COUNT(*) INTO n FROM user_tab_columns
WHERE table_name = 'ITEMS' AND column_name = 'ACTIVE';
IF n = 0 THEN
        EXECUTE IMMEDIATE 'ALTER TABLE items ADD (active NUMBER(1) DEFAULT 1 NOT NULL)';
END IF;

SELECT COUNT(*) INTO n FROM user_tab_columns
WHERE table_name = 'ITEMS' AND column_name = 'PURCHASE_PRICE';
IF n = 0 THEN
        EXECUTE IMMEDIATE 'ALTER TABLE items ADD (purchase_price NUMBER(15,2))';
END IF;
END;
/

-- 2) La vue : stock = achats - ventes - retours fournisseurs + retours clients.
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

-- 3) Controle : doit afficher les produits avec leur quantite.
SELECT code, name, quantity FROM v_stock ORDER BY name;
