-- ============================================================
-- 02b_primary_keys.sql  (Yassine)
-- Ajoute les cles primaires manquantes (partie B de schema.sql
-- jamais appliquee sur la base importee du dump).
-- Sans ces cles, la migration 03_payments.sql refuse de partir.
--
-- A lancer connecte en POS, AVANT 03_payments.sql.
-- Idempotent : relancable sans danger.
-- Si une table contient des doublons ou des NULL dans sa cle,
-- le script le signale et saute cette table au lieu de planter.
-- ============================================================
SET SERVEROUTPUT ON
SET BLANKLINES ON

DECLARE
    -- Petit helper : ajoute la cle primaire si elle manque
    -- et si les donnees le permettent.
PROCEDURE ajouter_pk(p_table VARCHAR2, p_colonne VARCHAR2, p_nom VARCHAR2) IS
        n NUMBER;
BEGIN
SELECT COUNT(*) INTO n FROM user_constraints
WHERE constraint_type = 'P' AND table_name = UPPER(p_table);
IF n > 0 THEN
            DBMS_OUTPUT.PUT_LINE(p_table || ' : cle primaire deja presente.');
            RETURN;
END IF;
EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM ' || p_table
    || ' WHERE ' || p_colonne || ' IS NULL' INTO n;
IF n > 0 THEN
            DBMS_OUTPUT.PUT_LINE(p_table || ' : ' || n || ' NULL dans '
                || p_colonne || ', cle NON ajoutee, a nettoyer.');
            RETURN;
END IF;
EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM (SELECT ' || p_colonne
    || ' FROM ' || p_table || ' GROUP BY ' || p_colonne
    || ' HAVING COUNT(*) > 1)' INTO n;
IF n > 0 THEN
            DBMS_OUTPUT.PUT_LINE(p_table || ' : ' || n || ' doublon(s) de '
                || p_colonne || ', cle NON ajoutee, a nettoyer.');
            RETURN;
END IF;
EXECUTE IMMEDIATE 'ALTER TABLE ' || p_table
    || ' ADD CONSTRAINT ' || p_nom
    || ' PRIMARY KEY (' || p_colonne || ')';
DBMS_OUTPUT.PUT_LINE(p_table || ' : cle primaire ajoutee.');
END;
BEGIN
    ajouter_pk('uoms',             'uom_id',         'pk_uoms');
    ajouter_pk('items',            'item_id',        'pk_items');
    ajouter_pk('item_prices',      'item_price_id',  'pk_item_prices');
    ajouter_pk('customers',        'customer_id',    'pk_customers');
    ajouter_pk('purchases',        'order_id',       'pk_purchases');
    ajouter_pk('sales',            'order_id',       'pk_sales');
    ajouter_pk('purchase_returns', 'order_id',       'pk_purchase_returns');
    ajouter_pk('sale_returns',     'order_id',       'pk_sale_returns');
END;
/

-- Controle : doit afficher les 8 tables avec leur cle primaire.
SELECT table_name, constraint_name
FROM user_constraints
WHERE constraint_type = 'P'
ORDER BY table_name;
