-- Renommage du code type d'article IMPSER -> IMPSERV (spec SFE v2.0 §7).
-- Exécuter une fois, avant le démarrage de la nouvelle version (ddl-auto=update ne migre pas les données).
-- Sauvegarder la base avant exécution.
BEGIN;
UPDATE sfe_items SET item_type = 'IMPSERV' WHERE item_type = 'IMPSER';
UPDATE sfe_invoice_lines SET item_type = 'IMPSERV' WHERE item_type = 'IMPSER';
UPDATE sfe_parameter_entries SET entry_code = 'IMPSERV' WHERE table_code = 'ITEM_TYPE' AND entry_code = 'IMPSER';
COMMIT;
