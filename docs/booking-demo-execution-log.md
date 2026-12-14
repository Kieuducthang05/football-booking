# Nhật ký triển khai bản demo đặt sân

Kế hoạch: [BD-00..10](booking-demo-implementation-plan.md). Việc hoãn: [DF-01..12](booking-demo-deferred-work.md). Quyết định: DEC-012. Ngày khởi tạo tài liệu: 2026-12-15.

## Bảng trạng thái

| Task | Trạng thái | Evidence / việc còn lại |
|---|---|---|
| BD-00 | DONE (DOCS ONLY) | Đã rà code/docs và lập plan/deferred ledger; kiểm tra tài liệu ghi dưới đây |
| BD-01 | DONE | 389 backend + 107 frontend tests PASS; build PASS; chứng cứ và biên nhận remote dưới đây |
| BD-02 | BLOCKED_DEPENDENCY | Chờ BD-01 |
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
