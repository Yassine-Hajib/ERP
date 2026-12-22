-- ERP: migration incrementale du module Produits de Yassine.
-- Oracle 19c/21c, SQL*Plus, utilisateur POS dans la PDB applicative.
-- Fermer tous les clients ERP et sauvegarder POS avant execution.
-- Ne recree aucune table et ne supprime aucune donnee.
-- Oracle valide implicitement le DDL : une erreur tardive ne peut pas annuler le DDL deja passe.
SET SERVEROUTPUT ON
SET DEFINE OFF
WHENEVER SQLERROR EXIT SQL.SQLCODE

DECLARE
    n NUMBER;
    v_item_max NUMBER;
    v_price_max NUMBER;
    v_conflicts NUMBER;
    v_table_name VARCHAR2(128);
    v_tables SYS.ODCIVARCHAR2LIST := SYS.ODCIVARCHAR2LIST(
        'ITEMS','ITEM_PRICES','UOMS','PURCHASE_DETAILS','SALE_DETAILS',
        'PURCHASE_RETURN_DETAILS','SALE_RETURN_DETAILS');

    FUNCTION has_column(p_table VARCHAR2, p_column VARCHAR2) RETURN BOOLEAN IS
        c NUMBER;
    BEGIN
        SELECT COUNT(*) INTO c FROM user_tab_columns
         WHERE table_name=p_table AND column_name=p_column;
        RETURN c=1;
    END;

    PROCEDURE run_ddl(p_sql VARCHAR2) IS
    BEGIN
        DBMS_OUTPUT.PUT_LINE('DDL: ' || p_sql);
        EXECUTE IMMEDIATE p_sql;
    END;

    PROCEDURE check_sequence(p_name VARCHAR2, p_max NUMBER) IS
        c NUMBER;
        v_next NUMBER;
        v_cache NUMBER;
        v_increment NUMBER;
        v_cycle VARCHAR2(1);
    BEGIN
        SELECT COUNT(*) INTO c FROM user_sequences WHERE sequence_name=p_name;
        IF c=0 THEN
            IF p_max >= 9223372036854775807 THEN
                RAISE_APPLICATION_ERROR(-20010,'Maximum Java long atteint : '||p_name);
            END IF;
            RETURN;
        END IF;
        SELECT last_number, cache_size, increment_by, cycle_flag
          INTO v_next, v_cache, v_increment, v_cycle
          FROM user_sequences WHERE sequence_name=p_name;
        -- Pour NOCACHE, LAST_NUMBER correspond a la prochaine valeur disponible.
        -- Ne pas modifier/recreer une sequence existante en cas de doute.
        IF v_next <= p_max OR v_next > 9223372036854775807 OR v_cache<>0
           OR v_increment<>1 OR v_cycle<>'N' THEN
            RAISE_APPLICATION_ERROR(-20011,
                'Sequence existante a verifier manuellement : '||p_name);
        END IF;
    END;

    PROCEDURE ensure_sequence(p_name VARCHAR2, p_max NUMBER) IS
        c NUMBER;
    BEGIN
        SELECT COUNT(*) INTO c FROM user_sequences WHERE sequence_name=p_name;
        IF c=0 THEN
            run_ddl('CREATE SEQUENCE '||p_name||' START WITH '||
                TO_CHAR(p_max+1,'TM9','NLS_NUMERIC_CHARACTERS=''.,''')||
                ' INCREMENT BY 1 NOCACHE NOCYCLE');
        END IF;
    END;

    PROCEDURE check_pk(p_table VARCHAR2, p_column VARCHAR2) IS
        c NUMBER;
        v_name VARCHAR2(128);
        v_status VARCHAR2(8);
        v_validated VARCHAR2(13);
    BEGIN
        SELECT COUNT(*) INTO c FROM user_constraints
         WHERE table_name=p_table AND constraint_type='P';
        IF c>0 THEN
            SELECT constraint_name,status,validated INTO v_name,v_status,v_validated
              FROM user_constraints WHERE table_name=p_table AND constraint_type='P';
            SELECT COUNT(*) INTO c FROM user_cons_columns
             WHERE table_name=p_table AND constraint_name=v_name;
            IF c<>1 OR v_status<>'ENABLED' OR v_validated<>'VALIDATED' THEN
                RAISE_APPLICATION_ERROR(-20012,'Cle primaire existante a verifier : '||p_table);
            END IF;
            SELECT COUNT(*) INTO c FROM user_cons_columns
             WHERE table_name=p_table AND constraint_name=v_name AND column_name=p_column;
            IF c<>1 THEN RAISE_APPLICATION_ERROR(-20012,'Cle primaire inattendue : '||p_table); END IF;
        END IF;
    END;

    PROCEDURE ensure_pk(p_table VARCHAR2, p_column VARCHAR2, p_constraint VARCHAR2) IS
        c NUMBER;
    BEGIN
        SELECT COUNT(*) INTO c FROM user_constraints
         WHERE table_name=p_table AND constraint_type='P';
        IF c=0 THEN
            run_ddl('ALTER TABLE '||p_table||' ADD CONSTRAINT '||p_constraint||
                    ' PRIMARY KEY ('||p_column||')');
        END IF;
    END;

    PROCEDURE check_constraint(p_name VARCHAR2) IS
        c NUMBER;
        v_table VARCHAR2(128);
        v_type VARCHAR2(1);
        v_status VARCHAR2(8);
        v_validated VARCHAR2(13);
    BEGIN
        SELECT COUNT(*) INTO c FROM user_constraints WHERE constraint_name=p_name;
        IF c>0 THEN
            SELECT table_name,constraint_type,status,validated
              INTO v_table,v_type,v_status,v_validated
              FROM user_constraints WHERE constraint_name=p_name;
            IF v_table<>'ITEMS' OR v_type<>'C' OR v_status<>'ENABLED' OR v_validated<>'VALIDATED' THEN
                RAISE_APPLICATION_ERROR(-20013,'Contrainte existante a verifier : '||p_name);
            END IF;
        END IF;
    END;

    PROCEDURE ensure_check(p_name VARCHAR2,p_condition VARCHAR2) IS
        c NUMBER;
    BEGIN
        SELECT COUNT(*) INTO c FROM user_constraints WHERE constraint_name=p_name;
        IF c=0 THEN
            run_ddl('ALTER TABLE ITEMS ADD CONSTRAINT '||p_name||' CHECK ('||p_condition||')');
        END IF;
    END;
BEGIN
    IF SYS_CONTEXT('USERENV','SESSION_USER')<>'POS'
       OR SYS_CONTEXT('USERENV','CURRENT_SCHEMA')<>'POS' THEN
        RAISE_APPLICATION_ERROR(-20001,'Connectez-vous en tant que POS, pas SYS ou SYSTEM.');
    END IF;
    IF SYS_CONTEXT('USERENV','CON_NAME')='CDB$ROOT' THEN
        RAISE_APPLICATION_ERROR(-20002,'Connexion a la PDB applicative obligatoire.');
    END IF;
    DBMS_OUTPUT.PUT_LINE('Schema: '||SYS_CONTEXT('USERENV','CURRENT_SCHEMA')||
                         ' / PDB: '||SYS_CONTEXT('USERENV','CON_NAME'));

    FOR j IN 1..v_tables.COUNT LOOP
        v_table_name := v_tables(j);
        SELECT COUNT(*) INTO n FROM user_tables WHERE table_name=v_table_name;
        IF n<>1 THEN RAISE_APPLICATION_ERROR(-20003,'Table manquante : '||v_table_name); END IF;
    END LOOP;
    -- Validation des donnees AVANT la premiere modification de structure.
    EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM (SELECT item_id FROM items GROUP BY item_id '||
        'HAVING item_id IS NULL OR COUNT(*)>1)' INTO v_conflicts;
    IF v_conflicts>0 THEN RAISE_APPLICATION_ERROR(-20004,'ITEMS contient des identifiants nuls ou doubles.'); END IF;
    EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM (SELECT item_price_id FROM item_prices '||
        'GROUP BY item_price_id HAVING item_price_id IS NULL OR COUNT(*)>1)' INTO v_conflicts;
    IF v_conflicts>0 THEN RAISE_APPLICATION_ERROR(-20005,'ITEM_PRICES contient des identifiants nuls ou doubles.'); END IF;
    EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM (SELECT UPPER(TRIM(code)) FROM items '||
        'WHERE TRIM(code) IS NOT NULL GROUP BY UPPER(TRIM(code)) HAVING COUNT(*)>1)' INTO v_conflicts;
    IF v_conflicts>0 THEN RAISE_APPLICATION_ERROR(-20006,'Codes produits doublons (sans casse). Corriger avant migration.'); END IF;

    EXECUTE IMMEDIATE 'SELECT NVL(MAX(item_id),0) FROM items' INTO v_item_max;
    EXECUTE IMMEDIATE 'SELECT NVL(MAX(item_price_id),0) FROM item_prices' INTO v_price_max;
    EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM items WHERE item_id<1 OR item_id<>TRUNC(item_id) OR item_id>=9223372036854775807'
        INTO n;
    IF n>0 THEN RAISE_APPLICATION_ERROR(-20007,'ITEM_ID incompatible avec Java long.'); END IF;
    EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM item_prices WHERE item_price_id<1 OR item_price_id<>TRUNC(item_price_id) OR item_price_id>=9223372036854775807'
        INTO n;
    IF n>0 THEN RAISE_APPLICATION_ERROR(-20007,'ITEM_PRICE_ID incompatible avec Java long.'); END IF;

    IF has_column('ITEMS','ACTIVE') THEN
        SELECT COUNT(*) INTO n FROM user_tab_columns
         WHERE table_name='ITEMS' AND column_name='ACTIVE' AND data_type='NUMBER';
        IF n<>1 THEN RAISE_APPLICATION_ERROR(-20008,'Colonne ACTIVE incompatible.'); END IF;
        EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM items WHERE active IS NULL OR active NOT IN (0,1)' INTO n;
        IF n>0 THEN RAISE_APPLICATION_ERROR(-20008,'Valeurs ACTIVE invalides.'); END IF;
    END IF;
    IF has_column('ITEMS','PURCHASE_PRICE') THEN
        SELECT COUNT(*) INTO n FROM user_tab_columns
         WHERE table_name='ITEMS' AND column_name='PURCHASE_PRICE' AND data_type='NUMBER';
        IF n<>1 THEN RAISE_APPLICATION_ERROR(-20009,'Colonne PURCHASE_PRICE incompatible.'); END IF;
        EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM items WHERE purchase_price<0' INTO n;
        IF n>0 THEN RAISE_APPLICATION_ERROR(-20009,'Prix achat historiques negatifs.'); END IF;
    END IF;

    check_pk('ITEMS','ITEM_ID');
    check_pk('ITEM_PRICES','ITEM_PRICE_ID');
    check_constraint('CK_ITEMS_ACTIVE');
    check_constraint('CK_ITEMS_PPRICE');
    check_sequence('ITEMS_SEQ',v_item_max);
    check_sequence('ITEM_PRICES_SEQ',v_price_max);
    SELECT COUNT(*) INTO n FROM user_indexes WHERE index_name='UX_ITEMS_CODE_CI';
    IF n>0 THEN
        SELECT COUNT(*) INTO n FROM user_indexes WHERE index_name='UX_ITEMS_CODE_CI'
            AND table_name='ITEMS' AND uniqueness='UNIQUE' AND status='VALID';
        IF n<>1 THEN RAISE_APPLICATION_ERROR(-20014,'Index UX_ITEMS_CODE_CI a verifier.'); END IF;
    END IF;

    -- DDL incremental: uniquement le perimetre Produits.
    IF NOT has_column('ITEMS','ACTIVE') THEN
        run_ddl('ALTER TABLE ITEMS ADD (ACTIVE NUMBER(1) DEFAULT 1 NOT NULL)');
    ELSE
        SELECT COUNT(*) INTO n FROM user_tab_columns
         WHERE table_name='ITEMS' AND column_name='ACTIVE' AND nullable='Y';
        IF n>0 THEN run_ddl('ALTER TABLE ITEMS MODIFY (ACTIVE NOT NULL)'); END IF;
    END IF;
    IF NOT has_column('ITEMS','PURCHASE_PRICE') THEN
        run_ddl('ALTER TABLE ITEMS ADD (PURCHASE_PRICE NUMBER(15,2))');
    END IF;
    ensure_pk('ITEMS','ITEM_ID','PK_ITEMS');
    ensure_pk('ITEM_PRICES','ITEM_PRICE_ID','PK_ITEM_PRICES');
    ensure_check('CK_ITEMS_ACTIVE','ACTIVE IN (0,1)');
    ensure_check('CK_ITEMS_PPRICE','PURCHASE_PRICE IS NULL OR PURCHASE_PRICE>=0');
    SELECT COUNT(*) INTO n FROM user_indexes WHERE index_name='UX_ITEMS_CODE_CI';
    IF n=0 THEN run_ddl('CREATE UNIQUE INDEX UX_ITEMS_CODE_CI ON ITEMS (UPPER(TRIM(CODE)))'); END IF;
    ensure_sequence('ITEMS_SEQ',v_item_max);
    ensure_sequence('ITEM_PRICES_SEQ',v_price_max);
    DBMS_OUTPUT.PUT_LINE('Migration Produits terminee.');
END;
/

PROMPT === Verification colonnes ===
SELECT column_name,data_type,data_precision,data_scale,nullable
FROM user_tab_columns
WHERE table_name='ITEMS' AND column_name IN ('ACTIVE','PURCHASE_PRICE')
ORDER BY column_name;

PROMPT === Verification sequences ===
SELECT sequence_name,last_number FROM user_sequences
WHERE sequence_name IN ('ITEMS_SEQ','ITEM_PRICES_SEQ')
ORDER BY sequence_name;

PROMPT === Verification donnees conservees ===
SELECT COUNT(*) AS nombre_produits FROM items;
SELECT COUNT(*) AS nombre_prix FROM item_prices;
