-- =====================================================================
-- verify.sql : controles rapides apres installation ou migration.
-- Lecture seule : ce script ne modifie rien.
-- A lancer en tant que POS dans la PDB applicative, apres les
-- migrations 01 a 04. Lire le resultat attendu au-dessus de chaque requete.
-- =====================================================================
SET PAGESIZE 100
SET LINESIZE 160

PROMPT === 1. Qui suis-je ? Attendu : POS et le nom de la PDB (pas CDB$ROOT) ===
SELECT USER AS utilisateur, SYS_CONTEXT('USERENV','CON_NAME') AS pdb FROM dual;

PROMPT === 2. Tables attendues (14 lignes : 12 d origine + APP_USERS + PAYMENTS) ===
SELECT table_name FROM user_tables ORDER BY table_name;

PROMPT === 3. Vue V_STOCK et sequences attendues ===
SELECT view_name FROM user_views WHERE view_name = 'V_STOCK';
SELECT sequence_name FROM user_sequences ORDER BY sequence_name;

PROMPT === 4. Objets invalides. Attendu : 0 ligne ===
SELECT object_name, object_type, status FROM user_objects WHERE status <> 'VALID';

PROMPT === 5. Volumes. Attendu : des nombres > 0 pour produits et utilisateurs ===
SELECT (SELECT COUNT(*) FROM items)     AS produits,
       (SELECT COUNT(*) FROM app_users) AS utilisateurs,
       (SELECT COUNT(*) FROM sales)     AS ventes,
       (SELECT COUNT(*) FROM purchases) AS achats,
       (SELECT COUNT(*) FROM payments)  AS paiements
FROM dual;

PROMPT === 6. Utilisateurs par role. Attendu : au moins 1 ADMIN actif ===
SELECT role, active, COUNT(*) AS nombre FROM app_users GROUP BY role, active ORDER BY role;

PROMPT === 7. V_STOCK repond. Attendu : une ligne par produit, quantites lisibles ===
SELECT item_id, code, name, quantity FROM v_stock ORDER BY name FETCH FIRST 20 ROWS ONLY;

PROMPT === 8. Stock negatif. Attendu ideal : 0 ligne (sinon ventes sans stock a corriger) ===
SELECT item_id, code, name, quantity FROM v_stock WHERE quantity < 0 ORDER BY quantity;

PROMPT === 9. Stock faible (apres migration 04). Information, pas une erreur ===
SELECT s.code, s.name, s.quantity, i.min_stock
FROM v_stock s JOIN items i ON i.item_id = s.item_id
WHERE i.active = 1 AND s.quantity <= i.min_stock
ORDER BY s.quantity;

PROMPT === 10. Factures clients avec reste du. Information pour les encaissements ===
SELECT order_id, invoice_date, party_name, total_payble_amount,
       total_paid_amount, total_due_amount
FROM sales
WHERE NVL(total_due_amount, 0) > 0
ORDER BY invoice_date DESC FETCH FIRST 20 ROWS ONLY;

PROMPT === 11. Factures fournisseurs avec reste du. Information pour les decaissements ===
SELECT order_id, invoice_date, party_name, total_payble_amount,
       total_paid_amount, total_due_amount
FROM purchases
WHERE NVL(total_due_amount, 0) > 0
ORDER BY invoice_date DESC FETCH FIRST 20 ROWS ONLY;

PROMPT === 12. Produits sans prix. Attendu ideal : 0 (sinon marge/vente impossibles) ===
SELECT i.code, i.name, i.purchase_price
FROM items i
WHERE i.active = 1
  AND (i.purchase_price IS NULL
    OR NOT EXISTS (SELECT 1 FROM item_prices p
                   WHERE p.item_id = i.item_id
                     AND TRUNC(SYSDATE) BETWEEN p.effective_from AND p.effective_to))
ORDER BY i.name;

PROMPT === Verification terminee ===
