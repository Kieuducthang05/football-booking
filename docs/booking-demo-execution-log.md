# Nhật ký triển khai bản demo đặt sân

Kế hoạch: [BD-00..10](booking-demo-implementation-plan.md). Việc hoãn: [DF-01..12](booking-demo-deferred-work.md). Quyết định: DEC-012. Ngày khởi tạo tài liệu: 2026-12-15.

## Bảng trạng thái

| Task | Trạng thái | Evidence / việc còn lại |
|---|---|---|
| BD-00 | DONE (DOCS ONLY) | Đã rà code/docs và lập plan/deferred ledger; kiểm tra tài liệu ghi dưới đây |
| BD-01 | DONE | 389 backend + 107 frontend tests PASS; build PASS; chứng cứ và biên nhận remote dưới đây |
| BD-02 | DONE | V43 trên bf9e7e5/V42; clean verify 408/408 PASS; SHA bàn giao nằm trong receipt sau push |
| BD-03 | DONE | V44, checkout MOCK trên f6137b2. Xem kết quả BD-03 bên dưới |
| BD-04 | DONE | V45, reserve và worker MOCK, Owner CASH. Xem [bằng chứng BD-04](evidence/bd-04/README.md) |
| BD-05 | DONE | [HTTP, Chromium, rollback và hồi quy](evidence/bd-05/README.md) |
| BD-06 | DONE | [V46, expiry và callback MOCK](evidence/bd-06/README.md) |
| BD-07 | DONE | [V47, Owner offline và completion](evidence/bd-07/README.md) |
| BD-08 | DONE | [DT-23/24, quyền và trạng thái sau reload](evidence/bd-08/README.md) |
| BD-09 | DONE | [§8 đạt 32/32 local](evidence/bd-09/README.md), [CI đúng SHA](https://github.com/Kieuducthang05/football-booking/actions/runs/49803812126) |
| BD-10 | DONE (local) | [Runbook](booking-demo-runbook.md), [kiểm thử và hai lượt restart](evidence/bd-10/README.md). SHA và CI sau push ở receipt cục bộ |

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
## BD-02 — 2026-12-16 — bàn giao trên base S2-07/V42

- Chỉ BD-02. Base chính xác `bf9e7e58577ddc69a6a0d99f3bb424860a6c2283`, parent `71307f7`; worktree detached riêng `C:/Users/ADMIN/.codex/worktrees/bd02-v43/football-booking`, không dùng lại worktree S2-07. Checkout gốc giữ nguyên file/index/main/dirty S2-07/V39/receipt và thử nghiệm BD-02.
- Thử nghiệm trước trên base cũ dùng V41 và từng có 382/382 PASS; chỉ là lịch sử đối chứng, không phải gate bàn giao này. V41 chưa xuất bản đã chuyển thành V43 sau V42. Runtime không có V39/V41; fixture test giữ legacy riêng. Không hỗ trợ nâng tại chỗ DB đã chạy V39/V41; không sửa history, tolerance/outOfOrder hoặc cutover. Không truy cập DB/provider thật, không deploy.
- Import theo candidate/recheck manifest gốc. [Import audit](evidence/bd-02-v43/import-audit.json): bỏ hunk CancellationPolicyMigrationTests cũ, giữ nguyên bản S2-07 đã xuất bản; application.yaml, PostgresIntegrationTest, worker, ledger V42 và regression S2-07 không chép đè. V43 chỉ mở rộng provenance và lưu immutable observation NOT_APPLIED.
- Test mới kiểm tra fresh→V43; V40 có dữ liệu→V42→V43 và V42 có dữ liệu→V43, preservation booking/history/policy/payment/attempt/provider evidence/raw/online completion và completion attempt; thứ tự 38,40,42,43, validation/restart no-op. V41 legacy bị từ chối trước khi áp dụng V42/V43 và không sửa history. Test lịch sử V39 đã xuất bản giữ nguyên; fixture V39 không thuộc runtime.
- Signed-in HTTP thật (TCP random port, login/JWT, PostgreSQL17 riêng) kiểm tra capabilities/OpenAPI, quyền customer/Owner/Admin/anonymous, payload unknown, authoritative amount/relation, durable identity/replay/failure retry/TIMEOUT, concurrent same key, rollback attempt/event và không có payment/booking effect. Không API interception; không giả evidence VNPay. Frontend/checkout/payment application/refund/full demo E2E thuộc BD-03 trở đi, chưa xác minh.
- Gate full cuối phải là clean verify trên đúng candidate V43 mới. Chi tiết và biên nhận tại [evidence BD-02/V43](evidence/bd-02-v43/README.md). Chưa DONE/push cho đến khi gate và remote preflight đạt.

### BD-02 — DONE — 2026-12-16 00:52 (Asia/Bangkok)

- AC BD-02 đạt trên candidate mới; không dùng 382 tests cũ làm gate. `mvn.cmd -f backend/pom.xml clean verify`, worktree riêng, exit **0**, **408 passed / 63 suites / 0 failures / 0 errors / 0 skipped**, đóng gói JAR PASS; [clean-verify.txt](evidence/bd-02-v43/clean-verify.txt), [suite/test names](evidence/bd-02-v43/suites.json), [result](evidence/bd-02-v43/test-result.json). Trong đó 16 test BD-02 bao gồm ca legacy V41 mới; toàn bộ S2-07/VNPay regressions trên base đã xuất bản cũng PASS.
- Fresh đến V43 và cả hai nhánh có dữ liệu V40→V42→V43, V42→V43 PASS, thứ tự 38,40,42,43, validation/restart PASS. Legacy V39/V41 chỉ fixture riêng; runtime từ chối nâng tại chỗ lịch sử cũ, không sửa history hoặc tắt validation/outOfOrder.
- [Manifest/hash nguồn đã test](evidence/bd-02-v43/tested-source.json), [import audit](evidence/bd-02-v43/import-audit.json), [preservation](evidence/bd-02-v43/preservation.json). Checkout gốc 1000 file/index/main không đổi; mọi file S2-07 đã xuất bản giữ nguyên. Source staged phải khớp Git blob chuẩn hóa của nguồn test; chỉ khác chuẩn hóa CRLF/LF của Git, không hunk khác.
- [Push preflight](evidence/bd-02-v43/push-preflight.json), [workflow tại đúng parent](evidence/bd-02-v43/remote-workflows.json): remote parent bf9e7e5; chỉ CI build/test/validate, không webhook/deployment/environment/status deploy quan sát được. Một commit BD-02 từ detached HEAD, push thường HEAD:refs/heads/main, không đổi local main. SHA/local/remote và số commit được ghi sau push trong `docs/evidence/bd-02-v43/remote-verification.json` untracked, không tạo thêm commit.
- User entry đã kiểm thử: HTTP TCP loopback, login/JWT thật, PostgreSQL riêng; scope chỉ observation/provenance/auth/retry/no-effect. Không browser checkout/payment effect/refund/full demo E2E, không deploy hoặc DB/provider thật. Frontend không đổi. Không bắt đầu/mở BD-03. Không tuyên bố CI remote sau push đã xanh; kết quả này là gate local PostgreSQL sạch.

## BD-03 — 2026-12-16 — IN_PROGRESS

Worktree b7bd sạch, detached tại 74a30cc0325a8ae6d8ac0a6ba9ad9ceca2e0e3c0 (BD-02, parent bf9e7e5). Chỉ DT-08/09, checkout mô phỏng, guard, atomicity, replay, failure/retry/unknown và reload. Giữ nguyên V42/V43, VNPay/CASH và worker. Gate gồm PostgreSQL riêng, HTTP login, browser thật, regression, component và build.

### BD-03 — VERIFYING → FIXING → VERIFYING

- [Hợp đồng checkout](mock-checkout.md), [ma trận test và lệnh](evidence/bd-03/README.md), [manifest](evidence/bd-03/tested-source.json). POST /api/demo/bookings/{bookingId}/checkout, capability, V44, store evidence BD-02, central guard, UI khách và browser test riêng. Không sửa V42/V43, history hoặc checkout khác.
- [Lỗi và đối chiếu](evidence/bd-03/failures.txt). HTTP Owner bị method guard chặn nhưng trả 500 thay vì 403. Thêm matcher CUSTOMER vào SecurityConfig, giữ kiểm tra tại phương thức. Targeted 11/12 exit 1 → rerun 20/20 exit 0. Thêm kiểm tra số tiền sai, áp dụng lại observation, khởi động ứng dụng mới và isolation, 12/12 exit 0.
- Browser lần đầu có hai POST cho một double-click, backend ghi một effect và từ chối lần hai (409). Thêm khóa đồng bộ useRef trong lúc gửi và tải lại, không đổi assertion. Tách output tiến trình Node khỏi stream Surefire. Browser chạy lại 1/1 exit 0, đăng nhập và tạo cả ba booking thật qua UI, bốn POST tương ứng ba lần đầu và một retry. [Chromium](evidence/bd-03/browser.txt).
- Môi trường Windows chặn Docker pipe và esbuild đọc cấu hình trong sandbox. Chạy lại với quyền ngoài sandbox, PostgreSQL riêng, build exit 0. Lượt ghi UI ban đầu lỗi cú pháp script trước khi ghi, đã chạy lại đúng. Vitest mặc định 113/114 exit 1 do StadiumCard vốn kỳ vọng localhost:8080 trong khi jsdom fallback localhost:3000. Giữ nguyên test và mã stadium, đặt VITE_API_BASE_URL=http://localhost:8080 riêng cho Vitest, 114/114 exit 0. [Frontend](evidence/bd-03/frontend.txt). Production build và browser không đặt biến này.
- Plugin GitHub trả 404. Git xác thực hiện có đọc được origin/main và metadata GitHub của đúng repo. Parent có hai job CI failure, không lấy CI làm gate PASS. Không gọi provider, không dùng DB chung, không kiểm thử toàn bộ vòng đời hoặc Playwright cũ.

### BD-03 — DONE — 2026-12-16 (Asia/Bangkok)

- DT-08/09 đạt trên base 74a30cc0325a8ae6d8ac0a6ba9ad9ceca2e0e3c0. Root `mvn.cmd -f backend/pom.xml clean verify`, exit 0, **417/417, 64 suites**, 0 failure/error/skip, JAR PASS. [Maven](evidence/bd-03/clean-verify.txt), [suite/test](evidence/bd-03/suites.json), [kết quả](evidence/bd-03/result.json). Bao gồm VNPay, CASH, worker S2-07, migration fresh/upgrade V44 và startup isolation. Browser và frontend chạy riêng như trên.
- [Preflight](evidence/bd-03/push-preflight.json) đối chiếu SHA của main và blob workflow GitHub với bản đã đọc. Không thấy tự deploy trong CI, webhook, môi trường, deployment và status. Chỉ stage file BD-03 khớp manifest và tài liệu liên quan. Biên nhận Git sau push giữ untracked tại docs/evidence/bd-03/remote-verification.json để tránh commit tự tham chiếu.
- Chỉ BD-03. TIMEOUT giữ pending cho tới khi có bằng chứng mới. Không triển khai hoặc mở BD-04, không ghi DEMO_READY.

## BD-04 — IN_PROGRESS — 2026-12-16 02:43 (Asia/Bangkok)

Worktree 0e99 detached sạch tại f6137b273c7043d609ff8793a417b76fa994f764. Chỉ DT-13/14 và phần Owner ACK của DT-12. Gate gồm reservation trong transaction gọi, worker riêng, rollback/restart, quyền HTTP, PostgreSQL fresh/upgrade, regression và rà remote. Không mở hủy, expiry hoặc luồng tiền thật.

### BD-04 — VERIFYING → FIXING (môi trường) → VERIFYING

- [Hợp đồng và thứ tự khóa](demo-refunds.md). V45 additive, giữ V42..44. Tái sử dụng payment queries, kiểm tra ownership và nguồn, hai capability, UI chỉ đọc refund trên checkout MOCK. Không sửa chính sách hủy hoặc tạo API đặt entitlement.
- Lần Maven targeted đầu trong sandbox dừng ở testCompile, exit 1, javac không tìm thấy nhiều lớp ứng dụng dù đã compile main. Docker pipe trả Access denied. Chạy ngoài sandbox theo quyền nền tảng, không sửa quyền hay dependency, migration/isolation 11/11 và HTTP 6/6 exit 0. Sau đó bổ sung test giới hạn batch, số lần thử, trigger chống ghi vượt tiền từ writer cũ và test browser.
- npm ci offline thành công. Vite không đọc được thư mục cha khi nạp vite.config.ts trong sandbox, exit 1 trước test. Chạy lại ngoài sandbox, MockCheckout 8/8, Vitest 115/115 và build đều exit 0. Vitest dùng VITE_API_BASE_URL=http://localhost:8080 như BD-03. Build và Chromium không đặt biến này.
- Plugin GitHub trả 404, Git sandbox trả SEC_E_NO_CREDENTIALS. Đọc trực tiếp origin và metadata GitHub cùng repo qua Git đã xác thực, không lưu token. [Kiểm tra remote](evidence/bd-04/push-preflight.json) ghi CI **failure** của parent. Kết quả local độc lập với CI.

### BD-04 — DONE — 2026-12-16 04:06 (Asia/Bangkok)

- [Nguồn đã test](evidence/bd-04/tested-source.json) trên đúng base f6137b273c7043d609ff8793a417b76fa994f764. [Targeted cuối](evidence/bd-04/backend.txt) exit 0, 9/9 gồm 7 ca HTTP/PostgreSQL và 2 browser IT. Chromium 151 đọc đúng pending, failed, timeout, ACK và reload sau từng bước. Luồng checkout BD-03 vẫn đạt. [Frontend](evidence/bd-04/frontend.txt) 115/115 và production build exit 0.
- Từ root chạy `mvn.cmd -f backend/pom.xml clean verify`, exit 0, **426/426, 65 suite, 0 failure/error/skip**, đóng gói JAR thành công. [Tổng kết](evidence/bd-04/result.json) và [tên từng test](evidence/bd-04/suites.json). Bao gồm fresh và upgrade qua V44 tới V45, VNPay, S2-07 và isolation.
- DT-13/14 và phần Owner ACK trong DT-12 đạt. Giới hạn bằng chứng, cách dựng entitlement trong test, lệnh và kiểm tra quyền tại [ma trận BD-04](evidence/bd-04/README.md). Chưa kiểm chứng riêng CI revision mới, toàn bộ Playwright hoặc vòng đời hủy. Không đóng task production, không mở BD-05.
- Sau clean verify, origin/main đúng parent, workflow chỉ CI, không thấy auto-deploy. Bàn giao bằng một commit từ detached HEAD, push thường. Biên nhận sau push nằm ngoài commit tại `docs/evidence/bd-04/remote-verification.json`.

## BD-05 — IN_PROGRESS — 2026-12-16 04:43 (Asia/Bangkok)

Worktree 2446 sạch, detached tại ff9a40899562d6f51e9f35a8c06bc632844a1721. DT-10/11/12/15 gồm preview, hủy, quyền, cutoff, idempotency, race, rollback, đặt lại, reservation BD-04 và UI liên quan. Kiểm thử PostgreSQL riêng, HTTP đăng nhập, browser, hồi quy và preflight. Chỉ BD-05.

### BD-05 — VERIFYING → FIXING → VERIFYING

- [Thiết kế](demo-cancellation.md) và [ma trận](evidence/bd-05/README.md). GET preview cho hai vai trò, PATCH khách và Owner, capability, màn hình chi tiết, khóa và reservation BD-04. Không thêm migration. [Manifest](evidence/bd-05/tested-source.json) trên parent ff9a408.
- Docker pipe bị chặn trong sandbox, kiểm tra lại ngoài sandbox theo quyền nền tảng, Docker 28.0.4. npm ci offline exit 0. [Targeted](evidence/bd-05/backend.txt) từ root, regression ban đầu 11/11 exit 0. Lần cancellation đầu 9/10 exit 1. Hủy ngay sau TIMEOUT cần 200, thực tế 500 do TIMESTAMPTZ làm tròn lên khiến Clock đứng yên đọc sớm hơn giờ tạo occupancy. Đồng nhất với createdAt khi chênh tối đa 500 ns, chặn Clock lùi xa hơn. Đặt fixture vào nhánh làm tròn và thêm test lùi 1 giây.
- Lần chạy lại 10/10 exit 0, 7 HTTP PostgreSQL và 3 Chromium IT. [BD-05 browser](evidence/bd-05/chromium.txt) kiểm tra pending, partial và Owner full sau reload. [Frontend](evidence/bd-05/frontend.txt) 119/119, 35 file, build trước browser và build cuối exit 0. Chỉ Vitest đặt VITE_API_BASE_URL=http://localhost:8080.
- GitHub plugin trả 404, Git sandbox báo SEC_E_NO_CREDENTIALS. Truy vấn bằng Git đã xác thực với quyền nền tảng. CI trên parent đã lỗi backend exit 126 và frontend StadiumCard. Giữ nguyên CI, không suy ra CI PASS từ local.

### BD-05 — DONE — 2026-12-16 05:12 (Asia/Bangkok)

- DT-10/11/12/15 đạt. Từ root chạy `mvn.cmd -f backend/pom.xml clean verify`, exit 0, [433/433 trong 66 suite](evidence/bd-05/result.json), 0 failure/error/skip, JAR PASS. [Tên suite và test](evidence/bd-05/suites.json) gồm S2-07, VNPay, checkout, refund, isolation và migration. Không cộng 3 browser IT vào tổng này.
- [Preflight](evidence/bd-05/push-preflight.json) sau clean verify. origin/main khớp parent ff9a408, blob workflow trùng GitHub, chỉ CI, không thấy auto-deploy. Một commit detached và push thường HEAD:refs/heads/main. SHA và trạng thái remote sau push ghi riêng trong docs/evidence/bd-05/remote-verification.json untracked.
- Chỉ BD-05. Chưa kiểm thử toàn bộ Playwright, không tuyên bố CI xanh, DEMO_READY hay hoàn tất production. Không mở BD-06.

## BD-06 — IN_PROGRESS — 2026-12-16 05:44 (Asia/Bangkok)

Worktree bade sạch, detached tại 0e06f967bee8b50adc7c60963286cbcf925aad48. Chỉ DT-16..19, hết hạn đúng Clock, retry bền vững, callback MOCK và refund BD-04, replay, race, rollback và kiểm tra hiển thị. Gate local với PostgreSQL riêng, HTTP, Chromium, Vitest, build, clean verify và kiểm tra remote.

### BD-06 — VERIFYING → FIXING → VERIFYING

- [Thiết kế](demo-expiry.md), [ma trận](evidence/bd-06/README.md) và [manifest](evidence/bd-06/tested-source.json). V46 additive, worker và ADMIN POST expiry, callback theo attemptId trên observations, hiển thị review. Giữ contract VNPay và CASH. S2-04/S2-06 chỉ có bằng chứng nhánh demo.
- Ngoài sandbox theo approval nền tảng vì Docker pipe bị chặn và Vite không đọc được thư mục cha của vite.config.ts. Không thay quyền, settings hoặc workflow. npm ci offline exit 0. Trước khi sửa frontend, build và Vitest nhỏ trong sandbox exit 1 khi nạp config, chạy lại ngoài sandbox exit 0 và 8/8 MockCheckout.
- [Targeted](evidence/bd-06/targeted.txt) từ root. Lượt đầu trên V46, regression observation/checkout/migration/isolation 22/22 exit 0. ExpiryHttpTests 7/8 exit 1. Sai role phải nhận 403, method security chặn nhưng GlobalExceptionHandler trả 500. Bổ sung ADMIN matcher cụ thể tại SecurityConfig. Chạy lại 10 HTTP + 4 Chromium exit 0. Bổ sung rollback sau flush và replay sau S2-07. Lượt cuối trên manifest 11 HTTP + 4 Chromium exit 0, gồm 10 race bốn luồng. [Browser](evidence/bd-06/chromium.txt) không intercept.
- [Frontend](evidence/bd-06/frontend.txt) build và full Vitest hai lượt đều exit 0, 120/120 trong 35 file. Chỉ Vitest dùng VITE_API_BASE_URL=http://localhost:8080. Lượt chẩn đoán StadiumCard riêng không đặt biến này exit 1, nhận localhost:3000, expected localhost:8080 như CI của parent.
- Plugin GitHub trả 404, Git sandbox báo SEC_E_NO_CREDENTIALS. Dùng Git và GitHub API chỉ đọc theo quyền nền tảng. CI parent lỗi backend 126 ở bước chạy wrapper (mode 100644) và lỗi frontend nói trên. Không thay wrapper, test StadiumCard hoặc cấu hình CI.

### BD-06 — DONE — 2026-12-16 06:44 (Asia/Bangkok)

- DT-16/17/18/19 đạt. Từ root chạy `mvn.cmd -f backend/pom.xml clean verify`, exit 0, JAR thành công, [444/444 trong 67 suite](evidence/bd-06/result.json), 0 failure/error/skip, kể cả VNPay, S2-07, CASH, isolation và migration. [Tên từng test](evidence/bd-06/suites.json). Bốn browser IT chạy riêng.
- [Preflight](evidence/bd-06/push-preflight.json) sau clean verify khớp parent 0e06f96. Tree chỉ có ci.yml, khớp blob GitHub, không thấy auto-deploy. Bàn giao một commit từ detached HEAD, push thường HEAD:refs/heads/main. Biên nhận SHA thực và CI sau push nằm ngoài commit ở docs/evidence/bd-06/remote-verification.json.
- Không xác nhận CI xanh, toàn bộ Playwright, DEMO_READY, provider thật hay production. Không mở BD-07.

## BD-07 — IN_PROGRESS — 2026-12-16 15:35 +07:00

Worktree e2c1 sạch, detached. HEAD, origin/main và ls-remote cùng 926f33e3531815ee92f51f44a42f499d72ece948. Chỉ DT-20..22 và hành động Owner tương ứng. Kiểm tra quyền, replay, race, rollback, thời gian và giữ nguyên bằng chứng tài chính trên PostgreSQL riêng, HTTP, browser, build, Vitest và clean verify.

### BD-07 — VERIFYING → FIXING → VERIFYING

- npm ci offline exit 0. Build và Vitest MockCheckout trên base trong sandbox cùng exit 1 khi Vite không đọc được thư mục cha. Đã chạy lại ngoài sandbox theo quyền nền tảng, build exit 0 và 9/9 PASS. Docker Desktop ban đầu chưa chạy, khởi động bằng docker desktop start, kiểm tra server 28.0.4. GitHub plugin trả 404, Git trong sandbox lỗi Schannel. Đọc Git và GitHub API theo quyền nền tảng.
- [Hợp đồng và khóa](demo-offline.md), [manifest](evidence/bd-07/tested-source.json). V47 bổ sung cash_collections. Hồi quy đầu 45/45, frontend OwnerBookingManagement 10/10 và build exit 0. HTTP mới 3/4 exit 1. Worker hoàn tất trước, PATCH Owner cần 200 nhưng trả 500 vì LazyInitializationException khi dựng cancellationPolicySnapshotTiers sau transaction. Đưa mapping vào transaction REQUIRED của Owner, giữ nguyên worker và guard. Chạy lại 4 HTTP + 5 Chromium IT exit 0.
- Bổ sung kiểm tra sát endAt trước 1 ns, lưu paidAt cùng độ chính xác microsecond khi trả về và replay. Không thay đổi đồng hồ máy. Chỉ Vitest đặt VITE_API_BASE_URL=http://localhost:8080.

### BD-07 — DONE — 2026-12-16 15:54 (Asia/Bangkok)

- DT-20/21/22 và phần UI Owner đạt trong demo. [Targeted cuối](evidence/bd-07/targeted.txt) 5 HTTP + 5 Chromium IT exit 0, gồm 10 race mark-paid và hủy. [Chromium](evidence/bd-07/chromium.txt) đăng nhập, tạo offline, thu, tải lại và hoàn tất đúng endAt. [Frontend](evidence/bd-07/frontend.txt) build exit 0, Vitest 122/122 trong 35 file exit 0.
- Từ root chạy `mvn.cmd -f backend/pom.xml clean verify`, exit 0, [449/449 trong 68 suite](evidence/bd-07/result.json), 0 failure/error/skip, JAR PASS. [Danh sách test](evidence/bd-07/suites.json) gồm migration, 22 S2-07, VNPay, CASH ACK và BD-05/06. Browser IT chạy riêng.
- [Preflight](evidence/bd-07/push-preflight.json) sau clean verify khớp parent 926f33e. GitHub Actions liệt kê cả backend-ci.yml nhưng tree chỉ có ci.yml khớp blob local. Không có hook active, deployment, environment hay dấu hiệu tự deploy. CI parent lỗi backend exit 126, wrapper mode 100644 và frontend StadiumCard dòng 24. Giữ nguyên CI và hai phần này.
- Một commit detached, push thường HEAD:refs/heads/main. Biên nhận sau push tại docs/evidence/bd-07/remote-verification.json để untracked. Không xác nhận CI xanh, toàn bộ Playwright, settlement/payout, S2-08 production hoặc DEMO_READY. Không mở BD-08.

## BD-08 — IN_PROGRESS — 2026-12-16 16:51 +07:00

Worktree d701 detached sạch tại f561014d812d60e7cf9e6a3207bc6d6d3f0e2bfb, khớp refs/remotes/origin/main và receipt BD-07 lúc 15:57 +07. Chỉ DT-23/24. Kiểm tra thao tác theo quyền và Clock, nhãn MOCK, trạng thái sau reload, lịch trống và lỗi. Giữ S2-07, V47 và CI.

### BD-08 — VERIFYING → FIXING → VERIFYING

- Base đã cài phụ thuộc bằng npm ci offline. Vite không đọc được thư mục cha trong sandbox, build và test nhỏ dừng ở config, exit 1. Chạy lại theo quyền nền tảng trước khi sửa mã, build exit 0 và StadiumCard 1/1. Docker pipe cũng bị chặn trong sandbox, kiểm tra lại Docker Desktop 28.0.4 ngoài sandbox. Không thay quyền hoặc cấu hình CI.
- [30 file nguồn và test](evidence/bd-08/tested-source.json). GET chi tiết Customer và Owner thêm allowedActions, serverTime và paymentSummary. Giữ ownerActions. UI cập nhật lịch, lỗi và trạng thái lưu bền, chặn thao tác ngoài vai trò và giữ countdown chỉ để hiển thị. Không đổi migration, worker hoặc API lệnh.
- [Targeted](evidence/bd-08/targeted.txt) lần đầu 13/13 exit 0. Lượt journey 2/3 exit 1. Tại expiresAt của POST dự kiến chỉ còn CANCEL nhưng GET vẫn có MOCK_CHECKOUT. PostgreSQL làm tròn TIMESTAMPTZ tới microsecond, POST dùng Instant chưa làm tròn. Chuẩn hóa thời điểm tạo online theo microsecond trước khi chốt hạn. Thêm fixture dư 900 ns, đối chiếu POST và DB, kiểm tra ngay trước hạn 1 ns và đúng hạn. Lượt actions 25/25 exit 0.
- [Build và Vitest](evidence/bd-08/frontend.txt) chọn lọc 44/44 rồi 53/53 và đầy đủ 131/131 trong 35 file, exit 0. Chỉ Vitest dùng VITE_API_BASE_URL=http://localhost:8080. [Chromium](evidence/bd-08/chromium.txt) 6 IT cùng 2 HTTP, 8/8 exit 0. Booking 3 từ chọn ca và snapshot v1 qua thanh toán, hủy, refund 1 và ca trống trở lại trên lịch. Đã chọn ca lần nữa để kiểm tra khả dụng, không tạo đơn thứ hai.

### BD-08 — DONE — 2026-12-16 (+07:00)

- DT-23/24 đạt. [Ma trận và cách chạy](evidence/bd-08/README.md). Từ root chạy mvn.cmd -f backend/pom.xml clean verify, exit 0, [451/451 trong 69 suite](evidence/bd-08/result.json), 0 failure/error/skip. [Maven và JAR](evidence/bd-08/backend.txt) · [Tên test](evidence/bd-08/suites.json). Có 22 test S2-07, VNPay, migration và PostgreSQL riêng. Không cộng sáu browser IT vào tổng.
- Plugin GitHub trả 404. [Đối chiếu Git đã xác thực và API GitHub](evidence/bd-08/push-preflight.json) trên parent f561014. Tree chỉ có ci.yml, đúng blob đã đọc, không thấy tự deploy. CI parent lỗi wrapper mode 100644 exit 126 và StadiumCard dòng 24 với localhost:3000 thay cho localhost:8080. Giữ nguyên workflow, wrapper và test đó.
- Bàn giao đúng một commit detached và push thường HEAD:refs/heads/main khi parent còn khớp. Biên nhận SHA và CI sau push để ngoài commit tại docs/evidence/bd-08/remote-verification.json. Không xác nhận toàn bộ Playwright, CI xanh, tiền thật hoặc DEMO_READY. Dừng sau BD-08.

## BD-09 — 2026-12-16 (+07:00) — IN_PROGRESS → VERIFYING → FIXING → VERIFYING

- Chỉ BD-09. Worktree mới caa6 sạch, detached tại ba31cc04f3064bc30dbdef761746274eec302137. HEAD và origin/main cục bộ khớp receipt d701 lúc 17:13:46 +07. Giữ checkout gốc, index và main cục bộ tại 71307f7. AC theo §8, cùng một tree cho mã, không dùng kết quả lịch sử làm gate.
- Base cài npm ci offline. Build và StadiumCard trong sandbox dừng khi esbuild không đọc được thư mục cha. Docker pipe và index riêng ở Git common dir cũng bị chặn. Chạy lại theo quyền nền tảng. Build qua, StadiumCard tái hiện 1/1 lỗi. CI [49772503708](https://github.com/Kieuducthang05/football-booking/actions/runs/49772503708) trên parent báo backend 126 và src ảnh dùng localhost:3000 thay vì localhost:8080. Giữ nguyên blob LF của mvnw, đổi mode 100644 → 100755. Test đặt base tường minh, kiểm tra cả URL đầy đủ theo window.location.origin lẫn localhost:8080. Qua 2/2 không cần biến môi trường của máy.
- Playwright cũ 0/2 ở login do nút Google cũng khớp. Chọn đúng tên nút, xác nhận redirect /fields rồi click tới /account, giữ kiểm tra quay về tài khoản. Với Owner legacy, sau confirm không có quyền hoàn tất. Thêm phản hồi offline có COMPLETE để kiểm tra nút hiện đúng lúc. Dùng heading phân biệt booking code trùng breadcrumb. Cho riêng webServer build/preview 180s và strictPort, không tăng retry. Hai ca qua. Suite cũ dùng API fixtures, ghi riêng với năm ca thật.
- Lượt chọn lọc 29/29 (BookingActionsHttpTests, BookingCompletionMigrationTests, DemoIsolationTests, ExpiryHttpTests, CancellationHttpTests). Lượt nạp YAML với fixture qua 4/4. Demo ban đầu 5/5. Bổ sung đối chiếu v2 của cả hai snapshot offline, người giữ ca, số POST sau reload/back và bind server của DemoHttpFixture vào loopback.
- Khi rà DT-02 thêm negative HTTP sau lúc khởi động regression đầu, fieldId 999 trả 500 INTERNAL_ERROR thay vì 404. FK fk_field_occupancy_days_field kiểm tra trước khi service đọc field. Chỉ dịch 23503 của đúng FK đó tại create online sau kiểm tra replay. Không thay lookup hoặc khóa trên đường thành công. BookingActionsHttpTests qua 4/4 sau sửa. Không dùng lượt full cũ làm gate. [Source mới](evidence/bd-09/tested-source.json) là 601db7ab7953b60845564234b8af76892376b9ff, gồm toàn bộ 16 thay đổi code/test/mode. Mã frontend không đổi từ tree 7b30eeb1.

### BD-09 — BLOCKED — DT-30

- [Ma trận DT-01..32 và điều kiện chạy](evidence/bd-09/README.md). DT-01..29 và DT-31..32 đạt. DT-30 đạt cài mới và nâng từ lịch sử phát hành sạch V40 → V42 → V47, giữ evidence VNPay, policy, history và completion attempts. Cả V39 trực tiếp và V39 → V40 lịch sử đều bị Flyway từ chối với runtime hiện hành, dữ liệu không thay đổi. Chưa có đường nâng cấp V39 → V47 được thiết kế và chứng minh an toàn. Cần giải quyết riêng tiêu chí hỗ trợ V39 trước khi mở lại gate, không chạy conversion hoặc thay đổi Flyway history ở đây.
- [Backend](evidence/bd-09/backend.txt) và [tên từng test](evidence/bd-09/suites.json). Từ backend trong archive của source tree, Java 21, Docker Testcontainers PostgreSQL 17.11, .\mvnw.cmd -B clean test qua 454/454 trong 69 suite, không failure/error/skip. Bao gồm VNPay gateway 5, event 9, online effect 20, online completion migration 1, S2-07 22. Ba race có barrier mỗi loại 10 vòng đều qua. Sau đó .\mvnw.cmd -B -DskipTests package exit 0, JAR có 45 migration tới V47, không có V39/V41. Wrapper Windows cùng Maven 3.9.16 với CI. Preflight docker build qua sau khi chuyển từ pipe archive rỗng do chạy từ thư mục con sang build . tại backend đã trích xuất. Hai lệnh docker compose config theo CI qua. Không đổi workflow.
- [Frontend](evidence/bd-09/frontend.txt) từ frontend, npm.cmd ci --offline --no-fund --no-audit, npm.cmd test và npm.cmd test -- --maxWorkers=4 mỗi lượt 132/132 trên 35 file, không đặt VITE_API_BASE_URL. npm.cmd run build qua tsc/Vite. npm.cmd run test:e2e qua 2/2. [npm.cmd run test:e2e:demo](evidence/bd-09/chromium.txt) qua 5/5 riêng, Chromium 151, retries=0, UI → HTTP → PostgreSQL riêng, mock duy nhất ở provider. Không cộng lại các lượt thử hoặc cộng browser vào Surefire.
- git diff --check và git diff --cached --check. Chỉ stage BD-09. Không commit, không push, không có CI mới, không làm remote preflight phát hành khi gate còn chặn. Không deploy, không chạm DB dùng chung, không mở BD-10.

### BD-09 — tiếp tục DT-30 ngày 2026-12-16 — VERIFYING → FIXING → VERIFYING

- Thắng yêu cầu hoàn tất riêng BD-09. Giữ nguyên base ba31cc0, 23 file của tree stage b14e52aa và các kết quả của 601db7ab để đối chiếu. Chỉ thêm hai lớp test cùng fixture SQL vào phần mã. [Source mới](evidence/bd-09/final/tested-source.json) b9d65400c813fc89c45d02023055062517ceee6b. Không sửa migration runtime, Flyway history, profile triển khai hay workflow CI.
- [DT-30 và lệnh kiểm tra](evidence/bd-09/dt30.md). Đối chiếu V39 gốc chỉ đọc, S2-07 V42 và BD-02 V43 với receipt của 16ae và bd02-v43. V39 trùng nội dung V42 sau chuẩn hóa LF nhưng khác version. Giữ các test chặn tại chỗ. Thử chuyển sang DB mới riêng với cả lịch sử V39 và V39 → V40 có dữ liệu. Không suy diễn có DB V39 thật.
- Lượt đầu 0/2. Test từ chối legacy_occupancy_backfill_readiness vì V30 tự sinh báo cáo ngay cả trên DB trống. Hai báo cáo V30 mô tả từng lần khởi tạo, có timestamp riêng. Đưa cả hai vào kiểm tra bất biến cùng lịch sử Flyway của từng DB. Không sao chép đè hoặc bỏ qua chúng. Chạy lại 2/2 rồi bổ sung kiểm tra sai lệch dữ liệu, giờ UTC rõ ràng và digest hai phía.
- Lượt chốt .\mvnw.cmd -B -Dtest=V39UpgradeTests test qua 2/2 và lặp lại trong full suite. Cả hai chuyển sang V42 rồi chạy đủ V43–V47. [Checkpoint](evidence/bd-09/final/dt30.txt) khớp 18 bảng có dữ liệu và 10 sequence từ V39, 19 bảng và 11 sequence từ V39 → V40. Có thử sai history, shape, dữ liệu, đích bẩn, rollback sau FK, validate/restart và HTTP login/GET sau nâng. Không dùng DB ngoài Testcontainers. Chỉ kết luận cho fixture tổng hợp trong phạm vi demo. Sử dụng cho hệ thống khác cần đánh giá và phê duyệt riêng.
- [Frontend chạy lại](evidence/bd-09/final/frontend.txt) trên cùng mã. Node 22.14.0, không đặt VITE_API_BASE_URL. Từ frontend chạy npm.cmd ci --offline --no-fund --no-audit, npm.cmd test và npm.cmd test -- --maxWorkers=4. Mỗi lượt 132/132 trong 35 file. npm.cmd run build qua TypeScript và Vite. npm.cmd run test:e2e qua 2/2. [npm.cmd run test:e2e:demo](evidence/bd-09/final/chromium.txt) qua 5/5 riêng, Chromium 151, retries=0, không intercept auth, booking hoặc payment. DB đọc lại có một booking thắng DT-29, chủ sân hoàn tất đơn đã thu và worker hoàn tất đơn chưa thu ở DT-28, không mất quyền giữ sân mới ở DT-26/27.
- Preflight tương đương CI tại máy qua docker build --progress=plain --tag football-booking-api:bd09-caa6-v39 . trong bản trích xuất backend và docker compose --profile backup/restore -f compose.yaml -f compose.backup.yaml config --quiet cho từng profile, dùng biến giả trong ci.yml. Không triển khai dịch vụ.
- [Backend và JAR](evidence/bd-09/final/backend.txt), [từng test](evidence/bd-09/final/suites.json). Trong backend của archive b9d65400, Java 21, Maven 3.9.16, PostgreSQL 17.11 Testcontainers, .\mvnw.cmd -B clean test qua 456/456 trong 70 suite, 0 failure, 0 error, 0 skip. Bao gồm VNPay gateway 5, event 9, online effect 20, completion migration 1, S2-07 22, các profile mặc định, local, staging, prod, production và demo. Ba race tranh sân, trả tiền với hết hạn và hủy với trả tiền có barrier, mỗi loại 10 lượt. Sau khi xanh chạy .\mvnw.cmd -B -DskipTests package thành công. JAR chứa 45 migration tới V47 và không chứa V39/V41, fixture hoặc công cụ test.
- [Ma trận DT-01..32](evidence/bd-09/README.md) đạt toàn bộ §8 local. [Preflight 20:06 +07](evidence/bd-09/final/push-preflight.json) khớp ba31cc04f3064bc30dbdef761746274eec302137 trên ls-remote và GitHub API. Metadata còn tên backend-ci.yml nhưng cây Git tại SHA cha và candidate chỉ có ci.yml. Workflow chạy kiểm thử, build và kiểm tra cấu hình, không có bước deploy. Không có webhook, deployment, environment hoặc status context ngoài hai check của Actions.
- Kiểm tra git diff --check, git diff --cached --check và đối chiếu backend, frontend, scripts, .github với tree đã chạy. Chỉ một commit BD-09 nên SHA, đối chiếu git ls-remote --exit-code origin refs/heads/main sau git push origin HEAD:refs/heads/main và CI push của đúng SHA được lưu riêng ở docs/evidence/bd-09/remote-verification.json trong caa6. Chỉ kết luận DONE khi cả hai job thành công. Dừng ở BD-09.

### BD-09 — DONE — 2026-12-16

Đã đọc receipt cục bộ caa6 tại docs/evidence/bd-09/remote-verification.json. Đúng một commit 7846ea93a5af16bb38c338e6827f2347ab32768b trên origin/main lúc 20:07 +07. CI push 49803812126 thành công cả hai job lúc kiểm tra 20:15 +07.

## BD-10 — 2026-12-16 (+07) — READY → IN_PROGRESS → VERIFYING

- Bắt đầu tại 2e0b, detached sạch, HEAD và origin/main local trùng SHA trên. Bốn subtree backend, frontend, scripts và .github trùng [mã BD-09 đã test](evidence/bd-09/final/tested-source.json). Main cục bộ 71307f7 nằm ngoài phạm vi.
- AC theo §9 và §8. Cần tạo DB riêng, chạy JAR và UI, kiểm tra sau restart, diễn tập 90 giây và DT-25..29, kiểm tra hồi quy và chốt giới hạn. Chỉ bổ sung seed báo cáo và trình diễn bằng Chromium cùng tài liệu, không thay API, migration, runtime hoặc workflow.
- Bổ sung scripts/demo/seed-report.sql có guard và frontend/report-demo.mjs dùng Chromium với preview dist. [Runbook](booking-demo-runbook.md) ghi lệnh, env, tài khoản, kịch bản và phương án dự phòng. [Build](evidence/bd-10/build.txt) ghi SHA-256 và Git blob. Backend và cấu hình chạy giữ nguyên suốt lượt. Tệp seed ngoài Flyway và trình diễn ngoài bundle, không tham gia Maven. Không sửa mã sau khi diễn tập.
- [Hồi quy](evidence/bd-10/regression.txt). Docker bị chặn trong sandbox, đã chạy với approval. Backend dùng .\mvnw.cmd -B clean test, 70 suite, 456/456, 0 failure/error/skip. Sau đó .\mvnw.cmd -B -DskipTests package, 45 migration V1..47 trừ V39/V41, không có fixture test trong JAR. DT-30 giữ giới hạn side-by-side V39 và V39 → V40 tổng hợp. Frontend dùng npm.cmd ci --offline --no-fund --no-audit, test -- --maxWorkers=4 qua 132/132, run build và run test:e2e qua 2/2. Tất cả exit 0.
- [21:02–21:05](evidence/bd-10/restart.txt) theo giờ Bangkok. Docker Compose DB mới có marker, seed lặp không ghi thêm. Chromium đi từ policy đến ca trống, booking BK-XrbkEbGMAqAGtfh6MQ9F, trả MOCK 150.000, hủy, ACK hoàn 75.000 rồi kiểm tra đúng ca 06:00 ngày 21/12 đã trống. Dừng JVM và DB, mở lại cùng volume, đăng nhập lại, kiểm tra GET, UI và SQL, không sửa giao dịch thủ công. Exit 0.
- [21:06–21:07](evidence/bd-10/chromium.txt) tại frontend chạy npm.cmd run test:e2e:demo, exit 0. DT-25..29 qua 5/5, 0 retry, 0 skip, Clock test. Dist build lại khớp 68 tệp. DB test độc lập. [21:07–21:10](evidence/bd-10/headed.txt) reset bằng project mới và chạy story --headed, xác minh lại sau restart, exit 0. Đã dừng hai stack và giữ volume. Chưa thử riêng chế độ serve thủ công. Không xác minh thiết bị trình chiếu của hội đồng.
- Rà lại [DF-01..12](booking-demo-deferred-work.md), giữ DEFERRED. Không gọi provider, không deploy. Kiểm tra link mới, cú pháp PowerShell, whitespace, log và scope. Link receipt BD-01 lịch sử không có trong checkout này, giữ nguyên ngoài phạm vi. [Kiểm tra remote](evidence/bd-10/preflight.json) và review ci.yml không thấy tự deploy. Chỉ chốt DONE toàn phiên sau push thường, đối chiếu ref Git/API và CI push xanh trên đúng SHA trong receipt 2e0b docs/evidence/bd-10/remote-verification.json ngoài commit.
