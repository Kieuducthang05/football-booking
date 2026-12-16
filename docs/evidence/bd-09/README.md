# BD-09 • kiểm chứng tại caa6

**DT-30 đã kiểm chứng trên hai nhánh V39 tổng hợp.** [Quy trình kiểm tra](dt30.md) tạo DB đích riêng, kiểm tra dữ liệu rồi khởi động và đọc lại qua HTTP. Ứng dụng tiếp tục từ chối nâng tại chỗ DB có V39.

## Cách đọc kết quả

[Source](final/tested-source.json) ghi Git tree của mã đã chạy, trước khi thêm tài liệu. [Danh sách Surefire](final/suites.json) ghi đầy đủ tên lớp, tên phương thức và số lần chạy. Tên lớp ở dưới tương ứng với tệp Java cùng tên trong `backend/src/test/java/com/footballbooking` theo package trong JSON. [Backend](final/backend.txt) ghi kết quả từng suite, đóng gói và kiểm tra JAR. [Frontend](final/frontend.txt) ghi từng tệp Vitest và Playwright cũ. [Demo](final/chromium.txt) ghi từng kịch bản, số lần thực thi và dữ liệu đọc lại trực tiếp từ PostgreSQL.

| ID | Test và nội dung đối chiếu | Kết quả |
|---|---|---|
| DT-01 | OnlineBookingCancellationPolicyGateIntegrationTests • invalidPoliciesAreRejectedWithoutPersistingVersion, ownerCreatesImmutableVersionsAndCannotReadOrWriteForeignStadium, productionCreateFailsClosedWhenNoAuthoritativeCancellationPolicyExists, onlineAndOfflineSnapshotsRemainAtCreationVersionAfterPolicyUpdateAndReplay | PASS |
| DT-02 | BookingActionsHttpTests • invalidSelectionHasNoEffectAndOnlyServerSetsPriceTimeAndStatus. FixedSlotBookingIntegrationTests • createsAtomicFixedSlotSnapshotAndRejectsBlockedSlot, rejectsTemplateOwnedByAnotherField. BookingSnapshotTests và BookingTemporalSnapshotTests | PASS |
| DT-03 | FixedSlotBookingIntegrationTests • concurrentSameKeySameIntentReturnsOneCreatedOneReplayForSameBooking, rejectsMissingMalformedAndMismatchedIdempotencyKeys, commandKeyScopeIsPerCustomerAndNeverReplaysAnotherCustomersBooking | PASS |
| DT-04 | BookingActionsHttpTests • tenSameSlotRacesAcrossCustomers. FixedSlotBookingIntegrationTests • concurrentFixedSlotRequestsCreateOnlyOneBookingAndAdjacentSlotRemainsAvailable, overlappingConfiguredRangesAllowExactlyOneAtomicReservation, canonicalBlockClosureAndLegacyQuarantineAllRejectOnlineReserve | PASS |
| DT-05 | OnlineBookingCancellationPolicyGateIntegrationTests • injectedCreateReserveHistoryNotificationFailuresRollbackEntireGraph (8 bộ dữ liệu). FixedSlotBookingIntegrationTests • failureAfterOccupancyMutationRollsBackEverythingAndDoesNotConsumeKey | PASS |
| DT-06 | DemoIsolationTests, DefaultMockIsolationTests, MockObservationHttpTests • actualHttpLoginCapabilitiesOpenApiAndIsolation. MockMigrationTests • missingMarkerRefusesMigrationAndBootstrapRefusesOrdinaryDatabase. CancellationPolicyMigrationTests • freshMigrationSeedIsExplicitIdempotentAndRequiresDemoMarker | PASS |
| DT-07 | MockCheckoutHttpTests • principalStrictPayloadAndEqualityBoundary, MockObservationHttpTests • authorizationAndStrictPayloadDoNotPersistEvidence, OnlineBookingCancellationPolicyGateIntegrationTests • ownerCreatesImmutableVersionsAndCannotReadOrWriteForeignStadium, DT-29 | PASS |
| DT-08 | MockCheckoutHttpTests • tenBarrierRacesSameAndDifferentKeys, observationOnlySuccessResumesSameEvent, ledgerFaultRollsBackPaymentHistoryEvidenceAndKeepsClaim | PASS |
| DT-09 | MockCheckoutHttpTests • failureRetrySuccessReplayAndReload, freshApplicationReadsPaidAndUnknownWithoutCacheOrResubmission. MockCheckout.test.tsx, DT-25/27 | PASS |
| DT-10 | CancellationHttpTests • pendingTimeoutPreservesEvidenceAndReleasesOnceEvenAfterRebooking, tenCheckoutRacesWithDuplicateCancelAndRebook | PASS |
| DT-11 | CancellationHttpTests • snapshotCutoffHalfUpZeroFullAndStalePreview, startIsExclusiveForBothRolesAndPending, accessReasonOwnerFullAndAudit | PASS |
| DT-12 | CancellationHttpTests • accessReasonOwnerFullAndAudit, cashUnpaidAndPaidUseDifferentBoundaries. DemoRefundHttpTests • onlyOwnerOfOfflinePaidStadiumCanAcknowledgeOnce | PASS |
| DT-13 | DemoRefundHttpTests • concurrentTargetsSameKeyAndCompetingWorkersCannotMultiplyMoney, zeroWrongSourceAndOuterRollbackReserveNothing | PASS |
| DT-14 | DemoRefundHttpTests • failureTimeoutAndExplicitRetryKeepTheSameObligation, failedEffectRollsBackThenNewApplicationResumesCommittedEvidence, boundedBatchAndTechnicalRetryExhaustionDoNotLoseCapacity | PASS |
| DT-15 | CancellationHttpTests • rollbackAtEveryWriteThenRetry | PASS |
| DT-16 | ExpiryHttpTests • tenMinuteWindowBoundedScanPaidAndMetrics, releaseFaultBackoffCapAndPerItemIsolation, historyFaultPendingRetrySurvivesApplicationRestart | PASS |
| DT-17 | ExpiryHttpTests • tenBarrierRacesCallbackWorkerDuplicateAndCancellation, callbackAtEqualityRollsBackWithRefundAndReplaysAfterRebooking | PASS |
| DT-18 | ExpiryHttpTests • afterCancelOrExpiryDifferentCustomerHoldsSlotAndOnlyOneRefund, DT-27 | PASS |
| DT-19 | ExpiryHttpTests • partialRemainsPartialAndOtherChargeIsReview, replaySavedSuccessAtDeadlineWithoutNewAttempt, completedChargeRemainsReplayWithoutNewRefund, failureAtEqualityExpiresWithoutAssumingPaymentFailure. OnlinePaymentEffectIntegrationTests • lateSuccessForTerminalAndLegacyBookingsNeverRevivesOrRefunds | PASS |
| DT-20 | OfflineHttpTests • roleObjectSourceAndServerAmount, receiptRollbackReplayAndSeparateCashRefund, tenConcurrentDuplicateCollectionsVersusCancellation | PASS |
| DT-21 | OfflineHttpTests • endBoundaryAndManualWorkerRacePreserveEvidence. BookingAutoCompletionIntegrationTests • beforeExactAndAfterEndUseCanonicalInstantAndActualTransitionTime, onlinePaymentReviewRemainsUnresolvedAfterCompletion, duplicateRunsAndConcurrentWorkersPublishAndReleaseOnlyOnce | PASS |
| DT-22 | BookingAutoCompletionIntegrationTests • historyFailureRollsBackAndRetryRotatesWithoutLosingOtherBooking, synchronousPublicationFailureRollsBackAllBusinessEffects, crashAfterBusinessCommitBeforeAttemptMetadataIsHarmlessOnRerun. OfflineHttpTests • endBoundaryAndManualWorkerRacePreserveEvidence | PASS |
| DT-23 | bookingActions.test.ts, OwnerBookingManagement.test.tsx, MockCheckout.test.tsx, BookingPaymentPanel.test.tsx, BookingActionsHttpTests | PASS |
| DT-24 | CreateBookingPage.test.tsx, CustomerBookings.test.tsx, CancellationAction.test.tsx, MockCheckout.test.tsx, DT-26/29 | PASS |
| DT-25 | DemoGateIT[25] • journey.spec.mjs, login → danh sách sân → chi tiết → đặt → MOCK → worker tại endAt → lịch sử → chi tiết | PASS |
| DT-26 | DemoGateIT[26] • hết hạn đúng expiresAt, GET và reload, customer 3 đặt lại slot của customer 2 | PASS |
| DT-27 | DemoGateIT[27] • cùng một ca, hủy pending, hủy đã trả, Owner hủy, TIMEOUT rồi hủy và callback sau khi khách khác đặt. Kiểm tra 3 ACK, số tiền và người giữ sân | PASS |
| DT-28 | DemoGateIT[28] • sửa policy thành v2, tạo hai booking offline, thu một khoản CASH và hoàn tất thủ công, worker hoàn tất đơn chưa thu, so sánh DB | PASS |
| DT-29 | DemoGateIT[29] • hai context submit cùng ca, 201/409, checkout anonymous 401 và foreign 404, reload/back, một attempt/charge | PASS |
| DT-30 | BookingCompletionMigrationTests • migrationPreservesAppliedPaymentLedgerAndUnknownLegacyTimes. CancellationPolicyMigrationTests • v39UpgradePreservesPaymentEvidenceCompletionHistoryAndUnknownSnapshots. MockMigrationTests • freshAndUpgradeAreAdditiveAndPreserveVnPayEvidence. FreshDatabaseMigrationTests, BookingSnapshotTests. [V39UpgradeTests • upgradeToCanonical47AndReadBack](final/dt30.txt) | PASS, DB mới |
| DT-31 | Full Surefire, gồm VnPayPaymentGatewayTests, VnPayEventIntegrationTests, OnlinePaymentEffectIntegrationTests, OnlinePaymentCompletionMigrationTests và BookingAutoCompletionIntegrationTests | PASS |
| DT-32 | Toàn bộ Vitest, tsc -b, Vite, customer-booking-flow.spec.ts và owner-booking-flow.spec.ts | PASS |

## Hai lịch sử Flyway

- Cài mới và nâng ứng dụng theo [S2-07](../s2-07/README.md) và [BD-02 V43](../bd-02-v43/README.md) dùng 38 → 40 → 42 → 43 → 44 → 45 → 46 → 47. Kiểm tra cả V40 và V42 có dữ liệu, validate, khởi động lại không áp thêm migration, FK, check, index, snapshot bất biến. So sánh dữ liệu booking, history, policy, attempt S2-07, payment, attempt VNPay, event, raw evidence và completion ledger trước/sau.
- V39 chỉ có trong fixture legacy. V39 và V42 cùng blob Git `c6f278c9c31fd1c7933bf559221505e1f189cb46` tạo cùng bảng và index. Test trực tiếp V39 có dữ liệu bắt lỗi `applied migration not resolved locally: 39` trước V40. Test lịch sử riêng áp V40 với location cũ rồi cũng bị runtime từ chối. JSONB của history và dữ liệu còn nguyên. Không thể coi việc đổi version hoặc bỏ validation là nâng cấp an toàn.
- Cả V39 và V39 → V40 được chuyển từ nguồn chỉ đọc sang DB chuẩn V42 mới, tiếp tục tới V47. So sánh 18 bảng và 10 sequence ở nhánh thứ nhất, 19 bảng và 11 sequence ở nhánh thứ hai. Cả hai giữ nguyên lịch sử riêng của từng DB, kể cả biên bản V30. Không sửa migration, schema hay Flyway history. Không thử trên DB dùng chung.

## Điều kiện thực thi

- Windows, Java 21.0.12, Maven wrapper 3.9.16, Docker Desktop 28.0.4, Testcontainers PostgreSQL 17 Alpine, Node 22.14.0. Thư mục `logs/bd09-v39` là bản trích xuất `git archive <sourceTree> backend scripts` trong caa6. Chạy wrapper từ thư mục backend của bản đó để tách target khỏi lượt trước. Chạy npm trong frontend của caa6. Đối chiếu Git tree của backend, scripts, frontend, .github và blob của từng thay đổi, không dựa vào HEAD gốc để xác định mã đã chạy.
- DemoIsolationTests nạp YAML bằng ConfigDataApplicationContextInitializer với fixture cục bộ, kiểm tra default → local, local, staging, prod, production, demo chưa bật. Kiểm tra độc lập việc loại 11 bean và lỗi startup khi bật ngoài demo, trộn profile, URL hoặc user sai. Context này không tạo kết nối tới môi trường triển khai. DefaultMockIsolationTests kiểm tra HTTP dưới profile test, MockObservationHttpTests và DemoGateIT kiểm tra demo bật thật. DB không marker từ chối provenance MOCK, migration strategy và seed.
- Mỗi race dùng CyclicBarrier với giới hạn chờ 10 giây và Future 20 giây, 10 ca riêng biệt trong mỗi phương thức. Same-slot kiểm tra 201/409, đúng người thắng, một history, một occupancy. Cancel-vs-payment dùng hai yêu cầu hủy và một checkout, so tiền với intent, đặt lại rồi replay. Payment-vs-expiry có worker, hủy và hai callback ở đúng deadline, một chuyển trạng thái, release, một callback và một nghĩa vụ hoàn toàn phần. Các vòng lặp nằm trong số test JUnit.
- `npm run test:e2e:demo` build rồi gọi `mvn -B -Dtest=DemoGateIT test` (Maven hệ thống 3.9.11). JUnit tạo DB có marker bằng Testcontainers và fixture mới cho từng ca, khởi động Spring Boot ở cổng ngẫu nhiên trên loopback, chuyển cổng và ngày cho Playwright. Vite preview tại localhost:5173 chuyển tiếp /api, không intercept auth/booking/payment. Chỉ điều khiển Clock và gọi worker trong test, không sửa trạng thái nghiệp vụ bằng SQL. Admin kích hoạt refund và ACK qua HTTP, callback trễ cũng đi HTTP. Không gửi tiền, không gọi provider thật. Chromium một worker, retries=0. Nếu lỗi xem browser.log, trace và screenshot dưới backend/target/DT-* trước lần clean tiếp theo. Không đưa trace có token vào Git.
- Preflight local dùng lệnh trong [ci.yml](../../../.github/workflows/ci.yml) với wrapper Windows, tag image local riêng, env giả từ workflow, npm ci offline từ lockfile. Git mode của mvnw là 100755, bản tar có bit x, nội dung LF giữ nguyên. Không có bước deploy trong workflow này. Preflight local không xác nhận tình trạng GitHub Actions cho một SHA mới.

## Lượt trước khi bổ sung DT-30

[Source 601db7ab](tested-source.json) và kết quả [backend](backend.txt), [suite](suites.json), [frontend](frontend.txt), [demo](chromium.txt) giữ nguyên để đối chiếu. Lượt này dừng ở việc chặn V39. Chỉ dùng bằng chứng trong thư mục final cho kết luận cuối.
