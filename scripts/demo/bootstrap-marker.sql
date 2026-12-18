-- Docker initdb only, before Flyway. Refuse an existing application database.
DO $$
BEGIN
    IF current_database() !~ '^football_booking_demo_[a-z0-9_]+$' OR current_user <> 'football_booking_demo'
       OR EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema='public') THEN
        RAISE EXCEPTION 'Demo bootstrap requires a pristine dedicated demo database and role';
    END IF;
END $$;
CREATE TABLE public.booking_demo_environment(environment TEXT PRIMARY KEY CHECK(environment='DEMO'));
INSERT INTO public.booking_demo_environment VALUES ('DEMO');
