-- Run once after the demo application has bootstrapped its synthetic administrator.
-- No customer transactions here. All booking/payment/refund writes go through HTTP.
DO $$
DECLARE
    demo_owner bigint;
    venue bigint;
    pitch bigint;
    plan bigint;
BEGIN
    IF current_database() <> 'football_booking_demo_local' OR current_user <> 'football_booking_demo'
       OR (SELECT environment FROM public.booking_demo_environment) IS DISTINCT FROM 'DEMO'
       OR NOT EXISTS (SELECT FROM public.flyway_schema_history WHERE version='47' AND success) THEN
        RAISE EXCEPTION 'Expected a marked, migrated local demo';
    END IF;
    PERFORM pg_advisory_xact_lock(100047);
    IF EXISTS (SELECT FROM stadiums WHERE name='Demo' AND owner_id IN
               (SELECT id FROM users WHERE role='OWNER' AND email='demo1@example.com')) THEN
        RAISE NOTICE 'Report already seeded, leaving data unchanged';
        RETURN;
    END IF;
    IF (SELECT count(*) FROM users) <> 1
       OR NOT EXISTS (SELECT FROM users WHERE email='demo4@example.com' AND role='ADMIN')
       OR EXISTS (SELECT FROM stadiums) THEN
        RAISE EXCEPTION 'Use a fresh DB with the synthetic admin only';
    END IF;
    -- All four synthetic accounts use the public fixture password set at bootstrap.
    INSERT INTO users(email,password_hash,full_name,role,status)
    SELECT 'demo'||n||'@example.com',password_hash,'Demo',
           CASE WHEN n=1 THEN 'OWNER' ELSE 'CUSTOMER' END,'ACTIVE'
    FROM users CROSS JOIN generate_series(1,3) n WHERE email='demo4@example.com' ORDER BY n;
    SELECT id INTO STRICT demo_owner FROM users WHERE email='demo1@example.com';
    INSERT INTO stadiums(owner_id,name,address,city,phone,status)
    VALUES(demo_owner,'Demo','Local','City','+84900000000','ACTIVE') RETURNING id INTO venue;
    INSERT INTO fields(stadium_id,name,field_type,status)
    VALUES(venue,'Field','FIVE_A_SIDE','ACTIVE') RETURNING id INTO pitch;
    INSERT INTO stadium_cancellation_policies(stadium_id,version,created_by,created_at,tiers)
    VALUES(venue,1,demo_owner,now(),'[{"cutoffMinutes":0,"refundPercentage":0},{"cutoffMinutes":60,"refundPercentage":50}]');
    INSERT INTO field_slot_plans(field_id,name,duration_minutes,break_minutes,window_start_time,
                                 window_end_time,effective_from,status)
    VALUES(pitch,'Demo',60,0,'06:00','18:00',CURRENT_DATE,'PUBLISHED') RETURNING id INTO plan;
    INSERT INTO field_slot_plan_days(slot_plan_id,day_of_week)
    SELECT plan,unnest(ARRAY['MONDAY','TUESDAY','WEDNESDAY','THURSDAY','FRIDAY','SATURDAY','SUNDAY']);
    INSERT INTO field_slot_templates(slot_plan_id,start_time,end_time,price_amount,display_order)
    SELECT plan,make_time(5+n,0,0),make_time(6+n,0,0),150000,n FROM generate_series(1,12) n;
END $$;
