# BD-02 / V43 — DONE

Base: bf9e7e58577ddc69a6a0d99f3bb424860a6c2283. Worktree detached riêng, không sửa local main/index/file của checkout gốc. Phạm vi chỉ hạ tầng/contract observation MOCK; không BD-03 hoặc giao dịch/provider/DB thật/deploy.

- [Import manifest](import-audit.json): đúng file BD-02 từ candidate/recheck cũ; giữ nguyên CancellationPolicyMigrationTests đã xuất bản, application.yaml, PostgresIntegrationTest và mọi file S2-07/V42. [Preservation](preservation.json): 1000 file gốc, index và main không đổi; không sửa file S2-07 đã xuất bản.
- [Nguồn gate mới](tested-source.json): V43 runtime duy nhất của BD-02, V41 cũ chỉ test fixture legacy-bd02. Thử nghiệm V41/382 tests ở base trước chỉ là lịch sử, không gate cuối.
- [Targeted](targeted.txt): 15/15 PASS trước khi bổ sung ca legacy V41. [Clean verify cuối](clean-verify.txt): exit 0, **408/408 PASS, 63 suites, 0 failure/error/skip**, bao gồm ca legacy V41 và toàn bộ regression trên V42+V43; JAR packaging PASS. [Suite/test names](suites.json), [result](test-result.json).
- `MockMigrationTests`: fresh→43; 40 có dữ liệu→42→43; 42 có dữ liệu→43; order 38,40,42,43; preservation financial/policy/history/raw evidence/completion ledger, validate và restart no-op. Legacy V41 bị từ chối không đổi history; regression V39 đã xuất bản không sửa.
- `MockObservationHttpTests`: HTTP TCP loopback random port + login/JWT thật + PostgreSQL17 Testcontainers riêng. Anonymous 401, Owner/Admin 403, foreign customer 404; payload/amount/status tự gửi bị 400; amount/identity server; failure retry, TIMEOUT không mở charge mới, duplicate/concurrent replay, event failure rollback; payment/booking giữ pending, evidence NOT_APPLIED, không ghi VNPay event. Payment fixture chỉ để kiểm thử foundation, không chứng minh checkout.
- `DemoIsolationTests` / `DefaultMockIsolationTests`: mặc định tắt, chỉ demo+flag, mixed/outside profiles startup fail, URL/role/marker/seed guards, capability/OpenAPI và không route mock bên ngoài demo; real VNPay/SMTP không có trong demo.
- [Preflight API](push-preflight.json), [workflow đúng parent](remote-workflows.json): chỉ CI test/build/compose validation; không có webhook/deployment/environment hoặc status provider deploy trong metadata đã đọc. Connector GitHub không truy cập được repo (404); dùng credential Git sẵn có trong bộ nhớ để đọc API, không ghi/in token.

Chưa hỗ trợ nâng tại chỗ DB đã chạy V39/V41 thử nghiệm; không sửa/cutover hoặc thay Flyway history. Chưa xác minh browser/UI checkout, payment application/confirmation/refund hoặc full demo E2E (BD-03 trở đi). Frontend không đổi; không dùng kết quả frontend cũ làm gate này. CI remote trước parent có failure, không tuyên bố CI remote xanh bằng test local.

Biên nhận SHA/push được tạo sau push dưới dạng untracked, không thêm commit để tránh tự tham chiếu SHA.
Log text chỉ chuẩn hóa khoảng trắng cuối dòng để diff --check sạch; không thay nội dung/kết quả, không đổi nguồn đã test.
