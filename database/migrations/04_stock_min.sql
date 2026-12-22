-- =====================================================================
-- Migration 04 : seuil d'alerte stock MIN_STOCK sur ITEMS
-- A lancer en tant que POS, dans la PDB applicative, apres 01 a 03.
-- Idempotent : on peut le relancer sans erreur.
--
-- Utilisation dans l'ecran Stock (Ali) : un produit est "en alerte"
-- quand V_STOCK.quantity <= ITEMS.min_stock.
-- Valeur par defaut : 5 (a ajuster produit par produit ensuite).
-- =====================================================================
SET SERVEROUTPUT ON
SET DEFINE OFF
WHENEVER SQLERROR EXIT SQL.SQLCODE

DECLARE
n NUMBER;
BEGIN
    IF SYS_CONTEXT('USERENV','SESSION_USER') <> 'POS'
       OR SYS_CONTEXT('USERENV','CURRENT_SCHEMA') <> 'POS' THEN
        RAISE_APPLICATION_ERROR(-20300, 'Connectez-vous en tant que POS, pas SYS ou SYSTEM.');
END IF;
    IF SYS_CONTEXT('USERENV','CON_NAME') = 'CDB$ROOT' THEN
        RAISE_APPLICATION_ERROR(-20301, 'Connectez-vous a la PDB applicative (ex. orclpdb).');
END IF;

    -- 1) La colonne, seulement si elle n'existe pas encore.
SELECT COUNT(*) INTO n FROM user_tab_columns
WHERE table_name = 'ITEMS' AND column_name = 'MIN_STOCK';
IF n = 0 THEN
        EXECUTE IMMEDIATE 'ALTER TABLE items ADD (min_stock NUMBER(12,2) DEFAULT 5 NOT NULL)';
        DBMS_OUTPUT.PUT_LINE('Colonne ITEMS.MIN_STOCK ajoutee (defaut 5).');
ELSE
        -- Colonne deja la : on remplit les eventuels NULL avec 5.
        EXECUTE IMMEDIATE 'UPDATE items SET min_stock = 5 WHERE min_stock IS NULL';
        DBMS_OUTPUT.PUT_LINE('Colonne ITEMS.MIN_STOCK deja presente.');
END IF;

    -- 2) Le seuil ne peut pas etre negatif.
SELECT COUNT(*) INTO n FROM user_constraints
WHERE constraint_name = 'CK_ITEMS_MIN_STOCK';
IF n = 0 THEN
        EXECUTE IMMEDIATE 'ALTER TABLE items ADD CONSTRAINT ck_items_min_stock CHECK (min_stock >= 0)';
END IF;

COMMIT;
DBMS_OUTPUT.PUT_LINE('Migration 04 terminee.');
END;
/

COMMENT ON COLUMN items.min_stock IS 'Seuil d alerte : stock faible si V_STOCK.quantity <= min_stock';

PROMPT === Verification ===
SELECT column_name, data_type, nullable FROM user_tab_columns
WHERE table_name = 'ITEMS' AND column_name = 'MIN_STOCK';
SELECT COUNT(*) AS produits, MIN(min_stock) AS seuil_min, MAX(min_stock) AS seuil_max FROM items;
