# Nhật ký triển khai bản demo đặt sân

Kế hoạch: [BD-00..10](booking-demo-implementation-plan.md). Việc hoãn: [DF-01..12](booking-demo-deferred-work.md). Quyết định: DEC-012. Ngày khởi tạo tài liệu: 2026-12-15.

## Bảng trạng thái

| Task | Trạng thái | Evidence / việc còn lại |
|---|---|---|
| BD-00 | DONE (DOCS ONLY) | Đã rà code/docs và lập plan/deferred ledger; kiểm tra tài liệu ghi dưới đây |
| BD-01 | DONE | 389 backend + 107 frontend tests PASS; build PASS; chứng cứ và biên nhận remote dưới đây |
| BD-02 | VERIFYING | TEST_GATE_PASS: 382/382 trên nguồn sạch, đối chứng V39 PASS; không cần bàn giao S2-07 cho BD-02; lượt này không commit/push/DONE |
| BD-03 | BLOCKED_DEPENDENCY | Chờ BD-02 |
| BD-04 | BLOCKED_DEPENDENCY | Chờ BD-03 |
| BD-05 | BLOCKED_DEPENDENCY | Chờ BD-04 |
| BD-06 | BLOCKED_DEPENDENCY | Chờ BD-05 |
| BD-07 | BLOCKED_DEPENDENCY | Chờ BD-06 |
| BD-08 | BLOCKED_DEPENDENCY | Chờ BD-07 |
| BD-09 | BLOCKED_DEPENDENCY | Chờ BD-08; DT-01..32 chưa chạy |
| BD-10 | BLOCKED_DEPENDENCY | Chờ BD-09; chưa có runbook thực thi hoặc DEMO_READY |

## BD-00 — 2026-12-15

- Phạm vi: chỉ tài liệu; cập nhật scope demo theo yêu cầu người dùng, giữ production backlog và phần việc hoãn.
- Baseline: HEAD `ca32fb5`, worktree đã có code/test/migration/docs S2-07 modified/untracked trước lượt công việc này. Không reset/commit hoặc sửa code đó.
- Đã đối chiếu: policy gate luôn từ chối online create; canonical cancel/expiry còn guard chặn; VNPay local foundation/confirmation đã có; completion S2-07 đã có; UI còn actions legacy và Playwright hiện tại mock API.
- Sản phẩm: plan, deferred ledger, execution log, DEC-012 và liên kết trạng thái/backlog/risk/contract docs.
- Xác minh tài liệu: Node.js kiểm tra 12 tài liệu/29 liên kết nội bộ, đủ 11 task BD/32 nhóm DT/12 việc DF; UTF-8, code fence và conflict markers PASS (exit 0). `git -c core.safecrlf=false diff --check` PASS (exit 0). Review lại replay charge sau partial cancellation để tránh tạo nhầm full refund; bổ sung policy snapshot cho offline demo và lock order chung.
- Môi trường kiểm tra: Python WindowsApps alias không khởi động được; đã dùng Node.js để kiểm tra tài liệu thành công, không phải blocker triển khai ứng dụng.
- Runtime: không chạy backend/frontend/E2E trong task chỉ tài liệu. 347 backend tests lịch sử không được tính thành DT-01..32 PASS.
- Task tiếp theo: BD-01. Tạo runbook tại BD-10 khi lệnh/scripts/API đích đã được triển khai và xác minh; chưa tạo hướng dẫn chạy giả định là hoạt động.

## Mẫu cho lượt triển khai tiếp theo

```text
Task / state / ngày giờ:
Revision hoặc dirty diff đang kiểm thử:
AC đã đạt / còn thiếu:
Files / migration / API đổi:
DT-ID -> tên test/file -> evidence:
Lệnh + working directory + exit code + số pass/fail/skip:
Failure -> nguyên nhân -> fix -> kết quả chạy lại:
Deferred phát sinh / ảnh hưởng task gốc:
Task tiếp theo / blocker và bước gỡ:
```

## BD-01 — 2026-12-15 — IN_PROGRESS

- Phạm vi: chỉ BD-01 theo mục 5–6; dừng trước BD-02. Baseline HEAD `ca32fb5`; hashes các file dirty có trước: [baseline.json](evidence/bd-01/baseline.json). Giữ riêng S2-07, V39 và tài liệu BD-00 chưa commit.
- AC: versioned policy Owner API/UI, seed explicit, snapshot native online/offline; PostgreSQL missing/invalid/foreign/create/replay/race/rollback và migration/regression. Chưa tuyên bố PASS.
- Môi trường: Java 21/Maven 3.9.11 có sẵn; Docker daemon ban đầu tắt, đã khởi động Docker Desktop và xác nhận server 28.0.4. Dùng Testcontainers PostgreSQL 17 riêng, không DB production/giao dịch thật.

### BD-01 — VERIFYING

- Files/API: module policy mới; GET/PUT /api/owner/stadiums/{id}/cancellation-policy; V40; offline native snapshot; UI trên chi tiết địa điểm, thông báo policy online/offline; OpenAPI; seed explicit có marker guard. Contract: [cancellation-policy.md](cancellation-policy.md).
- Migration V39 giữ nguyên bytes. FreshDatabaseMigrationTests trước đó có ba assertion 39 (S2-07); BD-01 mở rộng thành số migration SQL thực tế trên classpath để kiểm chứng đầy đủ V40 và không phụ thuộc khoảng trống phiên bản trong checkout. Không thêm worker/scheduler, không sửa transition S2-07.
- Repo root: `mvn.cmd -f backend/pom.xml '-Dtest=OnlineBookingCancellationPolicyGateIntegrationTests,FixedSlotBookingIntegrationTests,OwnerOfflineBookingIntegrationTests' test`: exit 0, **46 passed / 0 failed / 0 skipped**; [targeted.log](evidence/bd-01/targeted.txt). Cùng slot và overlapping range chạy 10 lượt mỗi loại với barrier và timeout; adjacent vẫn thành công. Policy thật được seed explicit trong fixture, không còn bean fake gate cho hai suite create.
- Repo root: `mvn.cmd -f backend/pom.xml '-Dtest=CancellationPolicyMigrationTests' test`: exit 0, **2 passed / 0 failed / 0 skipped**; [policy-migrations.log](evidence/bd-01/policy-migrations.txt). Fresh DB không có policy mặc định; seed missing marker/foreign owner bị từ chối và replay no-op; upgrade V39 giữ nguyên financial evidence/completion ledger/unknown snapshots.
- frontend/: `npm.cmd test -- --maxWorkers=4`: exit 0, **107 passed / 33 files / 0 skipped**; [frontend-tests-final2.log](evidence/bd-01/frontend-tests-final2.txt). `npm.cmd run build`: exit 0, TypeScript + Vite PASS; [frontend-build-final2.log](evidence/bd-01/frontend-build-final2.txt).
- Failure: lần full backend đầu có 8 lỗi fixture fault injection do SQL dollar quote bị viết thành một dấu `$`, trước khi đạt điểm inject. Expected là rollback toàn graph online/offline tại booking/reserve/history/notification; actual là fixture SQL syntax error. Đã sửa dollar quote thành `$$`, không đổi expected, không skip. Chờ rerun trước DONE.
- Lệnh sai working directory trong quá trình thao tác: Maven ở repo root không có POM (exit 1); Node dùng prefix frontend/ khi cwd đã là frontend (ENOENT); một lượt ghi log Node lỗi template literal. Không thay đổi sản phẩm ở các lệnh lỗi đó; đã dùng đúng cwd hoặc `-f backend/pom.xml` ở các lần thành công nêu trên.
- Còn thiếu: fault-injection rerun, full backend regression cuối, audit diff/commit/push/remote. BD-02 không được triển khai trong phiên này.
- Full backend đầu: 387 tests, 0 assertion failures, 8 fixture errors, 0 skipped; exit 1, [backend-full.log](evidence/bd-01/backend-full.txt). Rerun policy sau đó: 23 errors do Docker daemon không chạy, exit 1; [policy-final.log](evidence/bd-01/policy-final.txt). Đây là lỗi môi trường, chưa phải bằng chứng PASS cho test mới. Đã khởi động lại Docker Desktop để tiếp tục xác minh.
- Rerun sau sửa fixture và khôi phục Docker: `mvn.cmd -f backend/pom.xml '-Dtest=OnlineBookingCancellationPolicyGateIntegrationTests' test`, repo root, exit 0, **23 passed / 0 failed / 0 skipped**; [policy-rerun.txt](evidence/bd-01/policy-rerun.txt). Tám fault-injection ca mới đã thực sự đi tới điểm lỗi và xác nhận toàn graph rollback, sau đó cùng payload/key tạo lại thành công.

### Ma trận bằng chứng BD-01

| Yêu cầu | Test/file chứng minh |
|---|---|
| DT-01 policy version/validation/ownership | `OnlineBookingCancellationPolicyGateIntegrationTests.ownerCreatesImmutableVersionsAndCannotReadOrWriteForeignStadium`, `invalidPoliciesAreRejectedWithoutPersistingVersion` (8 payload), `concurrentOwnerUpdatesSerializeIntoDistinctVersions` |
| DT-01 native immutable, update/replay | `onlineAndOfflineSnapshotsRemainAtCreationVersionAfterPolicyUpdateAndReplay`: hai đường create giữ version 1 sau PUT; replay vẫn version 1; create tiếp lấy version 2; không nhận policy ID giả từ client |
| DT-02 create/missing policy | `productionCreateFailsClosedWhenNoAuthoritativeCancellationPolicyExists`, `offlineWithoutPolicyFailsClosedWithNoBookingOrPayment`; `FixedSlotBookingIntegrationTests.createsAtomicFixedSlotSnapshotAndRejectsBlockedSlot`; `OwnerOfflineBookingIntegrationTests` |
| DT-03 replay/key/conflict/foreign customer | `committedReplayReturnsSameBookingWithoutDuplicatingAtomicEffects`, `concurrentSameKeySameIntentReturnsOneCreatedOneReplayForSameBooking`, `rejectsMissingMalformedAndMismatchedIdempotencyKeys`, `commandKeyScopeIsPerCustomerAndNeverReplaysAnotherCustomersBooking` trong `FixedSlotBookingIntegrationTests` |
| DT-04 contention/protection | `concurrentFixedSlotRequestsCreateOnlyOneBookingAndAdjacentSlotRemainsAvailable` và `overlappingConfiguredRangesAllowExactlyOneAtomicReservation`: mỗi test 10 lượt có barrier; `canonicalBlockClosureAndLegacyQuarantineAllRejectOnlineReserve`; offline/online race trong `OwnerOfflineBookingIntegrationTests` |
| DT-05 rollback | `injectedCreateReserveHistoryNotificationFailuresRollbackEntireGraph` (4 vị trí × online/offline = 8); snapshot tiers, booking, payment, occupancy, history, notification đều 0 sau lỗi; retry thành công; các rollback test cũ giữ nguyên |
| Migration/seed | `CancellationPolicyMigrationTests`: fresh + upgrade tới V40, giữ nguyên evidence/ledger/history và legacy unknown, seed explicit/idempotent/marker/owner guard; `seedRefusesOrdinaryTestDatabaseEvenWithExplicitIds` |
| API/UI | `runtimeOpenApiExposesBothOwnerPolicyOperations`; `CancellationPolicyForm.test.tsx` 4 ca; `CreateBookingPage.test.tsx` thêm 2 policy errors; full Vitest + build |

DT-06..29 (ngoài phần policy/offline create nêu trên), full real-stack demo E2E và DEMO_READY thuộc các task sau, không được tuyên bố hoàn thành bằng bằng chứng BD-01. Không làm BD-02 trong phiên này.

### BD-01 — DONE — 2026-12-15 05:49 (Asia/Bangkok)

- Vòng đời: IN_PROGRESS → VERIFYING → FIXING (fixture/environment) → VERIFYING → DONE. AC BD-01 đều đạt; không đóng task S2-05A/S2-07 production hoặc BD-02 bằng kết quả này.
- Repo root: `mvn.cmd -f backend/pom.xml clean test`, exit **0**, **389 passed / 0 failures / 0 errors / 0 skipped**, PostgreSQL 17 Testcontainers; [backend-final.txt](evidence/bd-01/backend-final.txt), [từng suite và tên test](evidence/bd-01/backend-suites.json). Bao gồm fresh/upgrade policy, V39 completion regression, VNPay, replay/race và fault injection. Backend nguồn cuối không đổi sau lần chạy này.
- Frontend: 107/107 tests và TypeScript/Vite build PASS như evidence final2 ở trên. Không dùng H2, test skip, browser API interception, giao dịch thật hoặc DB production.
- Revision kiểm thử: HEAD baseline `ca32fb5` + code BD-01 + dirty S2-07 có trước; [hash nguồn đã test](evidence/bd-01/tested-code.json). Không coi commit BD-01 là commit chứa S2-07. Chỉ stage các đường dẫn trong [commit-paths.json](evidence/bd-01/commit-paths.json) và chứng cứ BD-01.
- [Preservation audit](evidence/bd-01/preservation.json): V39/worker/transition/config/test S2-07 giữ bytes; ngoại lệ liên quan được giải thích là ba migration count assertions mở rộng cho V40 và log/kế hoạch BD. Không renumber/chỉnh V39. V39 vẫn phải đi trước V40 khi nâng cấp DB demo; triển khai S2-07/V39 lên remote không nằm trong commit này.
- `git -c core.safecrlf=false diff --check` và kiểm tra staged diff PASS. Chỉ một commit BD-01; push thường `git push origin main`; không force-push. Biên nhận sau push (SHA/local/remote/count và kết quả xác minh): [remote-verification.json](evidence/bd-01/remote-verification.json), tạo sau khi Git trả kết quả để tránh self-reference SHA trong commit.
- Dừng sau BD-01 theo yêu cầu. Không bắt đầu BD-02; bootstrap demo marker/isolation/mock và các task còn lại giữ nguyên phạm vi/dependency trong kế hoạch.
- Bàn giao Git: thao tác bị ngắt đã tạo commit cục bộ nhưng ref `main` chứa 41 byte zero. Đã kiểm chứng object/parent/reflog, khôi phục ref đúng commit, rồi bổ sung các tài liệu/chứng cứ cuối vào chính commit chưa push (amend). Lịch sử cuối vẫn đúng một commit BD-01 sau baseline; không đổi file nguồn đã test. [Biên bản khôi phục](evidence/bd-01/git-recovery.json).

## BD-02 — 2026-12-15 — IN_PROGRESS → VERIFYING

- Phạm vi duy nhất BD-02; baseline local/remote `71307f7febdac72f55abe65de0244b670e0225a2` đã đối chiếu bằng `git ls-remote`. Không BD-03/checkout/effect/PAID/CONFIRMED; không giao dịch/network payment thật.
- Hash dirty có trước: [baseline.json](evidence/bd-02/baseline.json), gồm V39/S2-07 và biên nhận BD-01. Không stage/reset/stash các file này.
- Triển khai: profile/flag guard trước datasource; demo DB/role/marker trước Flyway; compose volume riêng và bootstrap pristine; SMTP/VNPay bị loại khỏi demo; capabilities; V41 additive MOCK + immutable attempt/event và isolation trigger; HTTP observation/read với ownership, key replay, FAILURE retry và TIMEOUT fail-closed. Contract: [mock-payment-foundation.md](mock-payment-foundation.md).
- Lỗi đã phát hiện: script sửa enum ban đầu tác động nhầm dòng switch MOMO (compile failure, đã sửa); URL Testcontainers có query loggerLevel bị strict demo guard từ chối (sửa fixture dùng URL không options); schema marker không rỗng khiến Flyway từ chối trước migration (demo baseline 0 sau marker/pristine guard); fixture temporal thiếu canonical interval/provenance và assertion UPDATE VNPay chạy tới immutable trigger trước check (sửa fixture đúng invariant, thêm INSERT âm tính để kiểm tra provider check). Các log thất bại được giữ; chưa dùng chúng làm PASS.
- Đang kiểm chứng blocker tiềm năng: origin/main có V40 nhưng V39 chỉ nằm trong dirty S2-07. Không giấu V39 vào commit BD-02; cần chứng minh đường triển khai ordered, không cho Flyway tự ignore lower version hoặc bật outOfOrder để né lỗi.
- Runtime test dùng server HTTP TCP, đăng nhập `/api/auth/login` thật và PostgreSQL17 Testcontainers riêng; không intercept API. Payment fixture trực tiếp chỉ cho observation foundation; không chứng minh flow checkout. Browser/UI và toàn vòng đời để BD-03..10.

### BD-02 — VERIFYING → BLOCKED

- Tập kiểm chứng: `git archive HEAD` + đúng [candidate-paths.json](evidence/bd-02/candidate-paths.json), không `.git`, không S2-07/V39 dirty. [Snapshot và hash](evidence/bd-02/candidate-snapshot.json); [hash code cuối khớp 100% lần full test](evidence/bd-02/tested-code.json). Tài liệu trạng thái/bằng chứng được bổ sung sau test; không đổi code/migration/config/test đã chạy full.
- Lệnh targeted: `mvn.cmd -f <snapshot>/backend/pom.xml -Dtest=DemoIsolationTests,DefaultMockIsolationTests,MockObservationHttpTests,MockMigrationTests test`, repo root, exit **0**, **15 passed / 0 failed / 0 skipped**; [candidate-targeted.txt](evidence/bd-02/candidate-targeted.txt). Sau đó siết tên DB SQL từ LIKE sang regex literal; bản regex cuối được kiểm tra trong full run dưới đây.
- Lệnh full: `mvn.cmd -f <snapshot>/backend/pom.xml clean test`, repo root, exit **1**, **382 tests: 381 passed / 0 assertion failures / 1 error / 0 skipped**; [candidate-full.txt](evidence/bd-02/candidate-full.txt), [từng suite/test](evidence/bd-02/candidate-suites.json). Toàn bộ 15 test BD-02, 9 FreshDatabaseMigrationTests và các suite VNPay/online payment đều PASS. Không gọi kết quả tổng là PASS.
- **Blocker xác nhận:** `CancellationPolicyMigrationTests.v39UpgradePreservesPaymentEvidenceCompletionHistoryAndUnknownSnapshots` yêu cầu target V39 nhưng actual là `No migration with a target version 39 could be found`. Origin/main ở baseline chỉ có V40, V39 vẫn ngoài Git. Không hạ target xuống V38, skip test, đưa V39 vào commit hoặc dùng dirty classpath để che lỗi.
- Kiểm chứng riêng trên worktree có V39 thật: `mvn.cmd -f backend/pom.xml -Dtest=MockMigrationTests,BookingAutoCompletionIntegrationTests,BookingCompletionMigrationTests test`, repo root, exit **0**, **25 passed / 0 failed / 0 skipped**; [ordered-v39-s207.txt](evidence/bd-02/ordered-v39-s207.txt). `lateV39CannotBeSilentlyDeliveredAfterV41` xác nhận Flyway chuẩn từ chối migration V39 được bổ sung sau V41; fresh/upgrade có thứ tự V39→V40→V41 hợp lệ. Kết quả này không thay thế gate trên tập commit.
- DT-06: `DemoIsolationTests` (profile/flag/DB URL/role + beans mặc định tắt), `DefaultMockIsolationTests` (capability/OpenAPI/route ngoài demo), `MockMigrationTests` (marker/bootstrap/provenance outside demo). DT-07: `authorizationAndStrictPayloadDoNotPersistEvidence` qua HTTP thật, foreign 404, Owner/Admin 403, anonymous 401, unknown fields/amount/outcome/key sai 400. Lỗi 500 của method authorization đã được sửa bằng role matcher tại security chain, không đổi expected 403.
- Phần foundation DT-09: `failureRetryReplayAndReadAreDurableWithoutFinancialEffects`, `timeoutPreventsNewChargeAndReplaySurvivesExpiry`, `concurrentSameKeyHasOneAttemptAndEvent`, `eventInsertFailureRollsBackAttemptAndRetryUsesSameCommand`. SUCCESS/FAILURE/TIMEOUT đều chỉ evidence NOT_APPLIED; amount server, identity persisted/immutable, failure có retry parent, timeout không mở charge mới. Chưa đánh dấu cả DT-09 PASS vì checkout/UI/restart flow thuộc BD-03.
- DT-30/31 chưa đạt tổng gate do thiếu V39 trong ordered baseline. Bước gỡ: cần bàn giao S2-07/V39 riêng và kiểm chứng đường nâng cấp trước khi đóng BD-02; không được tự commit các thay đổi bị người dùng loại trừ. Không bật outOfOrder hoặc chỉnh Flyway history để né blocker. Nếu DB local đã qua V40 thiếu V39, cần kế hoạch nâng cấp riêng trước khi sử dụng lại.
- [Preservation audit](evidence/bd-02/preservation.json): tất cả dirty file có trước, V39 và receipt BD-01 giữ nguyên SHA256; index trống. `git -c core.safecrlf=false diff --check` PASS. Không commit/push mới, local HEAD vẫn `71307f7febdac72f55abe65de0244b670e0225a2`; không có SHA BD-02 hoặc tuyên bố DONE. BD-03 vẫn BLOCKED_DEPENDENCY.
- Chưa xác minh: browser/frontend checkout hoặc full demo E2E, payment application/confirmation, refund, job/clock controls; không làm chúng trong BD-02. Frontend không đổi nên không chạy lại Vitest/build. Bằng chứng tập trung tại [BD-02 evidence](evidence/bd-02/README.md).
- Đối chứng cuối: `mvn.cmd -f backend/pom.xml -Dtest=CancellationPolicyMigrationTests test`, repo root với V39 thật ngoài tập commit, exit **0**, **2 passed / 0 failed / 0 skipped**; [v39-upgrade.txt](evidence/bd-02/v39-upgrade.txt). Cùng test upgrade V39 chỉ PASS khi có file prerequisite; không sửa test hoặc coi bản worktree này là tập nguồn có thể push.

### BD-02 — kiểm chứng hẹp sau BLOCKED — 2026-12-15 22:15 (Asia/Bangkok)

- Chỉ chuẩn bị/test theo chỉ đạo tiếp theo; **không commit/push**, không BD-03, không chạm V39/S2-07/receipt hoặc DB/provider thật. Các kết luận BLOCKED phía trên là lịch sử; đánh giá dependency mới bên dưới thay thế đề xuất phải bàn giao S2-07 trước BD-02.
- Rà dependency: V41 dùng users/bookings/payments/refunds và các cột đã có trước V39; không dùng completion ledger/index. Java/config/SQL BD-02 không import/gọi worker/boundary/store S2-07. [Dependency audit](evidence/bd-02/recheck/dependency-audit.md). Lỗi trước là setup test BD-01 giả định source set phải có target 39, không phải dependency schema BD-02.
- Chỉ đổi `CancellationPolicyMigrationTests`: lấy maximum version được Flyway resolve và < V40, yêu cầu >= V38; tên test đổi thành `latestPrePolicyUpgradePreservesPaymentEvidenceCompletionHistoryAndUnknownSnapshots`. Nếu source có V39, assert ledger phải tồn tại và tiếp tục chạy các assertion ledger cũ. **14/14 assertion cũ giữ nguyên**, thêm 2 assertion; không skip, không thêm ignore/tolerance/outOfOrder hoặc sửa migration/config runtime. [Assertion audit](evidence/bd-02/recheck/assertion-preservation.json).
- Snapshot mới: archive HEAD + [tập file dự kiến](evidence/bd-02/recheck/candidate-paths.json), gồm sửa setup test, loại toàn bộ dirty S2-07/V39; [receipt/hash](evidence/bd-02/recheck/candidate-snapshot.json). Không tái sử dụng target/classes từ dirty workspace.
- Clean targeted: `mvn.cmd -f <recheck-snapshot>/backend/pom.xml -Dtest=CancellationPolicyMigrationTests,MockMigrationTests test`, repo root, exit **0**, **5 passed / 0 failed / 0 skipped**; [clean-migrations.txt](evidence/bd-02/recheck/clean-migrations.txt). Log xác nhận `baseline=38 completionLedger=false`; fresh và bài riêng V40→41 giữ nguyên, evidence/snapshot/VNPay guards PASS.
- V39 đối chứng: `mvn.cmd -f backend/pom.xml -Dtest=CancellationPolicyMigrationTests test`, repo root, exit **0**, **2 passed / 0 failed / 0 skipped**; [with-v39-migrations.txt](evidence/bd-02/recheck/with-v39-migrations.txt). Log `baseline=39 completionLedger=true`; preservation/count/index/check assertions thực sự chạy. V39 nguyên bytes; không được tính là đã bàn giao.
- V39 bổ sung sau V41 vẫn bị Flyway chuẩn từ chối theo test âm tính giữ nguyên. Điều đó thuộc kế hoạch tích hợp S2-07 tương lai, không phải điều kiện để migration V41 độc lập chạy trên source set không có V39. Không đổi thứ tự hay lịch sử migration nào.
- Full clean gate cuối: `mvn.cmd -f <recheck-snapshot>/backend/pom.xml clean test`, repo root, exit **0**, **382 passed / 0 failures / 0 errors / 0 skipped**, kết thúc 22:20:43 Asia/Bangkok; [clean-full.txt](evidence/bd-02/recheck/clean-full.txt), [suite/test names](evidence/bd-02/recheck/clean-suites.json), [result.json](evidence/bd-02/recheck/result.json). Gồm 15 test BD-02 (HTTP/login thật, profile/isolation/auth/observation/retry/rollback), fresh/upgrade riêng V40→41, regression VNPay/S2-03 và toàn bộ regression có trong tập nguồn dự kiến commit.
- **Kết luận kiểm chứng: đã có phương án đạt đầy đủ gate kiểm thử BD-02 mà không cần bàn giao S2-07/V39.** Không phát hiện dependency schema thực sự. Bằng chứng clean không dựa vào classpath/file dirty. Đối chứng V39 giữ nguyên cho thấy các assertion ledger không bị bỏ khi V39 tồn tại. Test về lower-version delivery vẫn giữ nguyên; kế hoạch tích hợp S2-07 tương lai nằm ngoài kết luận BD-02 này.
- Code/test/config/migration/script hiện tại khớp hash snapshot đã test: [tested-code.json](evidence/bd-02/recheck/tested-code.json). Runtime BD-02/V41 trước lượt này và toàn bộ dirty S2-07/V39/receipt BD-01 giữ bytes: [runtime audit](evidence/bd-02/recheck/prior-runtime-preservation.json), [preservation.json](evidence/bd-02/recheck/preservation.json). Tài liệu/bằng chứng được cập nhật sau test; không thay nguồn đã test.
- Trạng thái **VERIFYING — TEST_GATE_PASS**, chưa DONE/handoff: người dùng giới hạn lượt này chỉ chuẩn bị/test, **KHÔNG commit/push**. Index trống, HEAD vẫn `71307f7febdac72f55abe65de0244b670e0225a2`, không có SHA BD-02. `git -c core.safecrlf=false diff --check` PASS. Không BD-03; chưa xác minh browser/checkout/payment effect/refund/full demo E2E, vẫn thuộc các task sau như phạm vi đã nêu.
