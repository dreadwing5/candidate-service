-- Core candidate table. Rows are soft-deleted (deleted_at) so that recruitment
-- history is not lost by accident; see docs/DESIGN.md for the trade-offs.
create table candidates (
    id                  uuid          primary key,
    first_name          varchar(100)  not null,
    last_name           varchar(100)  not null,
    email               varchar(254)  not null,
    phone               varchar(20),
    current_title       varchar(150),
    current_company     varchar(150),
    city                varchar(100),
    country             varchar(100),
    years_of_experience numeric(3, 1) not null check (years_of_experience >= 0),
    notice_period_days  integer       check (notice_period_days >= 0),
    status              varchar(20)   not null,
    source              varchar(20),
    version             bigint        not null default 0,
    created_at          timestamptz   not null,
    updated_at          timestamptz   not null,
    deleted_at          timestamptz
);

-- Email is stored lower-cased by the application. Uniqueness only applies to
-- active rows, so a deleted candidate can be re-created later.
create unique index ux_candidates_email_active on candidates (email) where deleted_at is null;

-- Indexes backing the filter parameters of GET /api/v1/candidates.
create index ix_candidates_status     on candidates (status)              where deleted_at is null;
create index ix_candidates_city       on candidates (lower(city))         where deleted_at is null;
create index ix_candidates_country    on candidates (lower(country))      where deleted_at is null;
create index ix_candidates_experience on candidates (years_of_experience) where deleted_at is null;
create index ix_candidates_created_at on candidates (created_at)          where deleted_at is null;

create table candidate_skills (
    candidate_id uuid        not null references candidates (id) on delete cascade,
    skill        varchar(50) not null,
    primary key (candidate_id, skill)
);

-- Supports "candidates with skill X" lookups (the PK only helps lookups by candidate).
create index ix_candidate_skills_skill on candidate_skills (skill);
