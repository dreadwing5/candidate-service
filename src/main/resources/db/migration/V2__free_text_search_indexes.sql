-- Free-text search (the "q" parameter) runs lower(column) LIKE '%term%'.
-- A leading wildcard cannot use a btree index, so these trigram GIN indexes
-- keep the search from degrading into a full table scan as the table grows.
create extension if not exists pg_trgm;

create index ix_candidates_first_name_trgm on candidates using gin (lower(first_name)      gin_trgm_ops);
create index ix_candidates_last_name_trgm  on candidates using gin (lower(last_name)       gin_trgm_ops);
create index ix_candidates_email_trgm      on candidates using gin (email                  gin_trgm_ops);
create index ix_candidates_title_trgm      on candidates using gin (lower(current_title)   gin_trgm_ops);
create index ix_candidates_company_trgm    on candidates using gin (lower(current_company) gin_trgm_ops);
