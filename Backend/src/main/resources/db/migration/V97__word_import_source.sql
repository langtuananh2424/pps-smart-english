ALTER TABLE import_batches DROP CONSTRAINT import_batches_source_check;
ALTER TABLE import_batches ADD CONSTRAINT import_batches_source_check CHECK (source IN ('PASTE', 'EXCEL', 'JSON', 'WORD'));
