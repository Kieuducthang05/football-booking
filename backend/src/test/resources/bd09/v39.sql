-- Synthetic rows for an empty historical Testcontainer only. No provider traffic.
SET LOCAL TIME ZONE 'UTC';
INSERT INTO users (email,password_hash,full_name,role,status) VALUES
 ('o@fixture.test','unused','Owner','OWNER','ACTIVE'),
 ('c@fixture.test','unused','Player','CUSTOMER','ACTIVE'),
 ('a@fixture.test','unused','Admin','ADMIN','ACTIVE');
INSERT INTO stadiums(owner_id,name,address,city,phone,status) VALUES (1,'DT30','Local','City','+84900000000','ACTIVE');
INSERT INTO fields(stadium_id,name,field_type,status) VALUES(1,'Field','FIVE_A_SIDE','ACTIVE');
INSERT INTO field_slot_plans(field_id,name,duration_minutes,break_minutes,window_start_time,window_end_time,effective_from,status)
VALUES (1,'Demo',60,0,'08:00','09:00','2020-01-01','PUBLISHED');
INSERT INTO field_slot_plan_days(slot_plan_id,day_of_week) VALUES(1,'MONDAY');
INSERT INTO field_slot_templates(slot_plan_id,start_time,end_time,price_amount,display_order)
VALUES(1,'08:00','09:00',150000,1);

INSERT INTO field_occupancy_days VALUES(1,'2025-01-06','2025-01-01'),(1,'2036-01-07','2025-01-02');
INSERT INTO field_slot_occupancies(id,field_id,booking_date,slot_plan_id,slot_template_id,start_at,end_at,
 source_type,source_id,created_at,created_actor_type,created_by,correlation_id,released_at,
 released_actor_type,release_reason,release_correlation_id)
SELECT gen_random_uuid(),1,booking_date,1,1,booking_date + time '01:00',booking_date + time '02:00',
 'ONLINE_BOOKING',gen_random_uuid(),created_at,'USER',2,gen_random_uuid(),
 CASE WHEN booking_date='2025-01-06' THEN timestamptz '2025-01-06 02:00Z' END,
 CASE WHEN booking_date='2025-01-06' THEN 'SYSTEM' END,
 CASE WHEN booking_date='2025-01-06' THEN 'Completed' END,
 CASE WHEN booking_date='2025-01-06' THEN gen_random_uuid() END
FROM field_occupancy_days;

INSERT INTO bookings(booking_code,customer_id,field_id,booking_date,start_time,end_time,unit_price,total_price,
 status,contact_name,contact_phone,created_at,updated_at,pricing_mode,slot_template_id,slot_duration_minutes,
 fixed_slot_price,booking_price_amount,gross_amount,snapshot_currency,financial_snapshot_provenance,
 cancellation_policy_snapshot_provenance,cancellation_policy_snapshot_schema_version,
 start_at,end_at,expires_at,completed_at,temporal_snapshot_provenance,occupancy_id,occupancy_source_id,
 occupancy_source_type,create_command_key,create_command_fingerprint)
SELECT 'BK-' || booking_date,2,1,booking_date,'08:00','09:00',150000,150000,
 CASE WHEN released_at IS NULL THEN 'PENDING_PAYMENT' ELSE 'COMPLETED' END,
 'Player','+84900000000',created_at,coalesce(released_at,created_at),'FIXED_SLOT',1,60,
 150000,150000,150000,'VND','NATIVE','NATIVE',1,start_at,end_at,created_at+interval '10 minutes',
 released_at,'NATIVE',id,source_id,source_type,gen_random_uuid(),repeat('d',64)
FROM field_slot_occupancies ORDER BY booking_date;
INSERT INTO occupancy_source_generations(occupancy_id,source_id,source_type,generation_number,booking_id,created_at)
SELECT occupancy_id,occupancy_source_id,occupancy_source_type,1,id,created_at FROM bookings;
INSERT INTO booking_cancellation_policy_snapshot_tiers VALUES(1,0,0,0),(1,1,60,50),(2,0,0,0),(2,1,60,50);
INSERT INTO booking_status_history(booking_id,old_status,new_status,actor_type,transition_source,correlation_id,reason,created_at)
VALUES(1,'PENDING_PAYMENT','CONFIRMED','SYSTEM','VERIFIED_PAYMENT_CALLBACK','fixture-1','Verified payment','2025-01-01 00:02Z'),
      (1,'CONFIRMED','COMPLETED','SYSTEM','SYSTEM_COMPLETION','fixture-2','End reached','2025-01-06 02:00Z');
INSERT INTO booking_completion_attempts VALUES(1,'2025-01-06 02:00Z','COMPLETED','END_REACHED',3);
INSERT INTO bookings(booking_code,customer_id,field_id,booking_date,start_time,end_time,unit_price,total_price,status,contact_name,contact_phone)
VALUES('BK-UNKNOWN',2,1,'2021-01-01','12:00','13:00',150000,150000,'CANCELLED','Player','+84900000000');

INSERT INTO payments(booking_id,amount,method,status,provider,payment_reference,provider_transaction_id,paid_at)
VALUES(1,150000,'VNPAY','PAID','VNPAY','PAY-V39','900001','2025-01-01 00:02Z');
INSERT INTO payment_attempts(attempt_id,payment_id,provider,merchant_transaction_reference,merchant_account_fingerprint,
 expected_amount,currency,request_ip_address,request_created_at,request_expires_at,created_at)
VALUES(gen_random_uuid(),1,'VNPAY','FBV39',repeat('a',64),150000,'VND','127.0.0.1',
 '2025-01-01','2025-01-01 00:10Z','2025-01-01');
INSERT INTO payment_provider_events(event_id,provider,event_fingerprint,attempt_id,payment_id,merchant_account_fingerprint,
 merchant_transaction_reference,provider_transaction_id,amount,currency,signature_verified,verification_status,
 normalized_result,effect_status,canonical_payload_hash,first_received_at,last_received_at,applied_event_id,effect_completed_at)
VALUES('00000000-0000-0000-0000-000000000010','VNPAY',repeat('b',64),1,1,repeat('a',64),'FBV39','900001',150000,'VND',
 true,'VERIFIED','SUCCESS','APPLIED',repeat('b',64),'2025-01-01 00:02Z','2025-01-01 00:02Z',
 '00000000-0000-0000-0000-000000000010','2025-01-01 00:02Z');
INSERT INTO online_payment_completions(payment_id,booking_id,applied_event_id,provider,merchant_account_fingerprint,provider_transaction_id,completed_at)
VALUES(1,1,'00000000-0000-0000-0000-000000000010','VNPAY',repeat('a',64),'900001','2025-01-01 00:02Z');
INSERT INTO payment_provider_event_raw_evidence(event_id,redacted_payload,payload_sha256,retained_at,purge_after)
VALUES('00000000-0000-0000-0000-000000000010','[REDACTED]',repeat('d',64),now(),now()+interval '180 days');
-- Preserve a consumed but unused ID too.
SELECT nextval('bookings_id_seq');
