-- =====================================================================
-- Migration 03 : table PAYMENTS (encaissements et decaissements)
-- A lancer en tant que POS, dans la PDB applicative, apres 01 et 02.
-- Idempotent : on peut le relancer, il ne recree rien qui existe deja.
--
-- Contrat pour l'ecran Encaissements (Anouar) et Decaissements (Ali) :
--   direction = 'ENTREE' : argent recu d'un client   -> sale_id rempli
--   direction = 'SORTIE' : argent paye a un fournisseur -> purchase_id rempli
--   amount toujours positif, paid_at = date du paiement.
-- Exemple d'insertion cote Java :
--   INSERT INTO payments (payment_id, direction, sale_id, partner_name,
--                         amount, method, paid_at, reference, created_by)
--   VALUES (payments_seq.NEXTVAL, 'ENTREE', ?, ?, ?, ?, SYSDATE, ?, ?)
-- =====================================================================
SET SERVEROUTPUT ON
SET DEFINE OFF
WHENEVER SQLERROR EXIT SQL.SQLCODE

DECLARE
n NUMBER;
    v_max NUMBER;
BEGIN
    -- Meme protection que les migrations 01 et 02.
    IF SYS_CONTEXT('USERENV','SESSION_USER') <> 'POS'
       OR SYS_CONTEXT('USERENV','CURRENT_SCHEMA') <> 'POS' THEN
        RAISE_APPLICATION_ERROR(-20200, 'Connectez-vous en tant que POS, pas SYS ou SYSTEM.');
END IF;
    IF SYS_CONTEXT('USERENV','CON_NAME') = 'CDB$ROOT' THEN
        RAISE_APPLICATION_ERROR(-20201, 'Connectez-vous a la PDB applicative (ex. orclpdb).');
END IF;

    -- Les cles etrangeres ont besoin des cles primaires de SALES et PURCHASES.
SELECT COUNT(*) INTO n FROM user_constraints
WHERE constraint_type = 'P' AND table_name IN ('SALES','PURCHASES');
IF n < 2 THEN
        RAISE_APPLICATION_ERROR(-20202,
            'Cle primaire manquante sur SALES ou PURCHASES : verifier le schema (partie B de schema.sql) avant cette migration.');
END IF;

    -- 1) La table, seulement si elle n'existe pas encore.
SELECT COUNT(*) INTO n FROM user_tables WHERE table_name = 'PAYMENTS';
IF n = 0 THEN
        EXECUTE IMMEDIATE '
            CREATE TABLE payments (
                payment_id   NUMBER        NOT NULL,
                direction    VARCHAR2(10)  NOT NULL,
                sale_id      NUMBER,
                purchase_id  NUMBER,
                partner_name VARCHAR2(120),
                amount       NUMBER(15,2)  NOT NULL,
                method       VARCHAR2(30),
                paid_at      DATE          DEFAULT SYSDATE NOT NULL,
                reference    VARCHAR2(100),
                created_by   VARCHAR2(60),
                created_at   TIMESTAMP     DEFAULT SYSTIMESTAMP NOT NULL,
                CONSTRAINT pk_payments PRIMARY KEY (payment_id),
                CONSTRAINT ck_payments_direction CHECK (direction IN (''ENTREE'',''SORTIE'')),
                CONSTRAINT ck_payments_amount CHECK (amount > 0),
                CONSTRAINT ck_payments_un_document CHECK (sale_id IS NULL OR purchase_id IS NULL),
                CONSTRAINT fk_payments_sale FOREIGN KEY (sale_id)
                    REFERENCES sales(order_id),
                CONSTRAINT fk_payments_purchase FOREIGN KEY (purchase_id)
                    REFERENCES purchases(order_id)
            )';
        DBMS_OUTPUT.PUT_LINE('Table PAYMENTS creee.');
ELSE
        DBMS_OUTPUT.PUT_LINE('Table PAYMENTS deja presente : rien a creer.');
END IF;

    -- 2) La sequence, demarree apres le plus grand id existant.
SELECT COUNT(*) INTO n FROM user_sequences WHERE sequence_name = 'PAYMENTS_SEQ';
IF n = 0 THEN
        EXECUTE IMMEDIATE 'SELECT NVL(MAX(payment_id),0) FROM payments' INTO v_max;
EXECUTE IMMEDIATE 'CREATE SEQUENCE payments_seq START WITH ' || (v_max + 1)
    || ' INCREMENT BY 1 NOCACHE NOCYCLE';
DBMS_OUTPUT.PUT_LINE('Sequence PAYMENTS_SEQ creee.');
END IF;

    -- 3) Deux index pour retrouver vite les paiements d'une facture.
SELECT COUNT(*) INTO n FROM user_indexes WHERE index_name = 'IX_PAYMENTS_SALE';
IF n = 0 THEN
        EXECUTE IMMEDIATE 'CREATE INDEX ix_payments_sale ON payments(sale_id)';
END IF;
SELECT COUNT(*) INTO n FROM user_indexes WHERE index_name = 'IX_PAYMENTS_PURCHASE';
IF n = 0 THEN
        EXECUTE IMMEDIATE 'CREATE INDEX ix_payments_purchase ON payments(purchase_id)';
END IF;

    DBMS_OUTPUT.PUT_LINE('Migration 03 terminee.');
END;
/

PROMPT === Verification ===
SELECT table_name FROM user_tables WHERE table_name = 'PAYMENTS';
SELECT COUNT(*) AS nombre_paiements FROM payments;
