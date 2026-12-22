-- ERP - Authentification locale. Oracle 19c/21c. Run as POS in the application PDB.
-- Close ERP, back up POS, then run via SQL*Plus. No credentials or default account are inserted.
SET SERVEROUTPUT ON
SET DEFINE OFF
WHENEVER SQLERROR EXIT SQL.SQLCODE

DECLARE
    c NUMBER;
    n NUMBER;
    v_max NUMBER;
    v_next NUMBER;
    v_cache NUMBER;
    v_inc NUMBER;
    v_cycle VARCHAR2(1);
    v_names SYS.ODCIVARCHAR2LIST := SYS.ODCIVARCHAR2LIST(
        'USER_ID','USERNAME','PASSWORD_HASH','ROLE','ACTIVE','CREATED');
    v_col VARCHAR2(128);

    FUNCTION has_column(p_name VARCHAR2) RETURN BOOLEAN IS
        x NUMBER;
    BEGIN
        SELECT COUNT(*) INTO x FROM user_tab_columns
         WHERE table_name='APP_USERS' AND column_name=p_name;
        RETURN x=1;
    END;

    PROCEDURE ddl(p_sql VARCHAR2) IS
    BEGIN
        EXECUTE IMMEDIATE p_sql;
    END;
BEGIN
    IF SYS_CONTEXT('USERENV','SESSION_USER') <> 'POS'
        OR SYS_CONTEXT('USERENV','CURRENT_SCHEMA') <> 'POS' THEN
        RAISE_APPLICATION_ERROR(-20100,'Connect as POS, not SYS or SYSTEM.');
    END IF;
    IF SYS_CONTEXT('USERENV','CON_NAME') = 'CDB$ROOT' THEN
        RAISE_APPLICATION_ERROR(-20101,'Connect to the application PDB.');
    END IF;

    SELECT COUNT(*) INTO c FROM user_tables WHERE table_name='APP_USERS';
    IF c=0 THEN
        ddl('CREATE TABLE app_users (
            user_id NUMBER NOT NULL,
            username VARCHAR2(60 CHAR) NOT NULL,
            password_hash VARCHAR2(200 CHAR) NOT NULL,
            role VARCHAR2(20 CHAR) NOT NULL,
            active NUMBER(1) DEFAULT 1 NOT NULL,
            failed_attempts NUMBER(5) DEFAULT 0 NOT NULL,
            locked_until TIMESTAMP,
            last_login TIMESTAMP,
            created TIMESTAMP DEFAULT SYSTIMESTAMP NOT NULL,
            CONSTRAINT pk_app_users PRIMARY KEY (user_id),
            CONSTRAINT uq_app_users_username UNIQUE (username),
            CONSTRAINT ck_app_users_role CHECK (role IN (''ADMIN'',''CASHIER'',''STOCK'')),
            CONSTRAINT ck_app_users_active CHECK (active IN (0,1)),
            CONSTRAINT ck_app_users_failures CHECK (failed_attempts BETWEEN 0 AND 5),
            CONSTRAINT ck_app_users_name CHECK (username=LOWER(TRIM(username)))
        )');
        DBMS_OUTPUT.PUT_LINE('APP_USERS created.');
    ELSE
        -- The earlier team schema might already have a minimal APP_USERS table.
        FOR j IN 1..v_names.COUNT LOOP
            v_col := v_names(j);
            IF NOT has_column(v_col) THEN
                RAISE_APPLICATION_ERROR(-20102,'Existing APP_USERS is incompatible: '||v_col);
            END IF;
        END LOOP;
        EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM app_users WHERE user_id<=0 OR user_id IS NULL '||
          'OR user_id<>TRUNC(user_id) OR user_id>=9223372036854775807 '||
          'OR username IS NULL OR username<>LOWER(TRIM(username)) OR active NOT IN (0,1) OR active IS NULL '||
          'OR role NOT IN (''ADMIN'',''CASHIER'',''STOCK'') OR role IS NULL' INTO n;
        IF n<>0 THEN RAISE_APPLICATION_ERROR(-20103,'Existing user records require review.'); END IF;
        EXECUTE IMMEDIATE 'SELECT COUNT(*) FROM app_users WHERE password_hash IS NULL '||
            'OR SUBSTR(password_hash,1,14) <> ''pbkdf2-sha256$''' INTO n;
        IF n<>0 THEN RAISE_APPLICATION_ERROR(-20104,'Existing password hashes require migration.'); END IF;
        IF NOT has_column('FAILED_ATTEMPTS') THEN
            ddl('ALTER TABLE app_users ADD (failed_attempts NUMBER(5) DEFAULT 0 NOT NULL)');
        END IF;
        IF NOT has_column('LOCKED_UNTIL') THEN
            ddl('ALTER TABLE app_users ADD (locked_until TIMESTAMP)');
        END IF;
        IF NOT has_column('LAST_LOGIN') THEN
            ddl('ALTER TABLE app_users ADD (last_login TIMESTAMP)');
        END IF;
    END IF;

    EXECUTE IMMEDIATE 'SELECT NVL(MAX(user_id),0) FROM app_users' INTO v_max;
    IF v_max>=9223372036854775807 THEN
        RAISE_APPLICATION_ERROR(-20105,'User identifier exhausted.');
    END IF;
    SELECT COUNT(*) INTO c FROM user_sequences WHERE sequence_name='APP_USERS_SEQ';
    IF c=0 THEN
        ddl('CREATE SEQUENCE app_users_seq START WITH '||
            TO_CHAR(v_max+1,'TM9','NLS_NUMERIC_CHARACTERS=''.,''')||
            ' INCREMENT BY 1 NOCACHE NOCYCLE');
    ELSE
        SELECT last_number,cache_size,increment_by,cycle_flag INTO v_next,v_cache,v_inc,v_cycle
        FROM user_sequences WHERE sequence_name='APP_USERS_SEQ';
        IF v_next<=v_max OR v_next>9223372036854775807 OR v_cache<>0 OR v_inc<>1 OR v_cycle<>'N' THEN
            RAISE_APPLICATION_ERROR(-20106,'Existing APP_USERS_SEQ requires review.');
        END IF;
    END IF;
    DBMS_OUTPUT.PUT_LINE('Authentication schema ready. Run the local admin bootstrap next.');
END;
/

SELECT column_name,data_type FROM user_tab_columns WHERE table_name='APP_USERS' ORDER BY column_id;
SELECT COUNT(*) AS nombre_comptes FROM app_users;
