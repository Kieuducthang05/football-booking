# Báo cáo cập nhật bảo mật — 08/10/2026

Repository: `football-booking-security`.
Nhánh: `security/disable-prod-api-docs`.
Tác giả commit: `Thanhduc15 <mtd150606@gmail.com>`.

## 1. Commit phần công việc tồn đọng

### `7ceaaa3` — quản lý file và khôi phục dữ liệu

- Kiểm tra tiêu đề, tên file và danh mục bằng chứng trước khi ghi file xuống ổ đĩa. Đăng ký dọn file khi giao dịch rollback; dọn phần file đã ghi nếu upload thất bại. Mục đích: hạn chế file mồ côi chiếm dung lượng hoặc chứa dữ liệu không còn được quản lý trong database.
- Áp dụng quota upload chung tại tầng service, bao phủ cả API file và luồng upload bằng chứng chủ sân. Mặc định 60 yêu cầu/giờ/người dùng, vẫn giữ giới hạn riêng cho post và chat. Quota chạy theo từng instance, không phải giới hạn dung lượng tổng hay quota phân tán.
- Thêm migration V37 và tác vụ thử lại việc xóa file vật lý. File đã đánh dấu DELETED nhưng chưa xóa thành công được giữ ở danh sách cần xử lý; một file lỗi không làm ngừng xử lý các file còn lại.
- Thay khôi phục trực tiếp bằng script kiểm tra archive trước khi thay dữ liệu: từ chối đường dẫn vượt thư mục, link, tên trùng, archive hỏng; staging file mới; giữ file cũ và hỗ trợ rollback khi thay thế thất bại. Mục đích: giảm rủi ro ghi đè ngoài phạm vi và mất dữ liệu trong quá trình restore.
- Cập nhật hướng dẫn triển khai và khôi phục. Restore cần dừng backend, đủ dung lượng staging và kiểm tra nguồn backup đáng tin cậy. Kiểm tra tính toàn vẹn gzip không xác thực người tạo backup.

### `bd45a8e` — quyền chặn trong cộng đồng

- Kiểm tra quan hệ chặn cả hai chiều với tác giả bài gốc mỗi lần trả bài chia sẻ. Bài gốc không được phép xem chỉ giữ mã tham chiếu và `available=false`; nội dung, tác giả, media, trạng thái quản trị và thời điểm tạo được che.
- Giữ lời bình của người chia sẻ khi người đó vẫn được phép tương tác với người xem. Không tải metadata media của bài gốc đã bị che.
- Chặn đọc chuỗi trả lời bằng ID bình luận gốc bị chặn; chặn gửi trả lời trước khi lưu bình luận hoặc tạo thông báo. Mục đích: ngăn dùng ID đã biết để tiếp tục tương tác sau khi chặn.
- Sửa giao diện để xử lý dữ liệu bị che, ngăn chia sẻ lại bài gốc không thể xem; làm mới cache cộng đồng sau thao tác chặn/bỏ chặn thành công.

Kiểm thử trước hai commit: 35 test backend đạt, 15 test frontend đạt, 7 test script restore đạt; TypeScript và kiểm tra whitespace đạt.

## 2. Hạng mục mới: thu hồi xác thực và phiên chat

### Vấn đề được xác nhận

Trước sửa đổi, đổi/đặt lại mật khẩu chỉ thu hồi refresh token. Access token còn thời hạn tiếp tục được chấp nhận. WebSocket chỉ kiểm tra JWT lúc CONNECT, nên subscription đã tạo có thể tiếp tục nhận nội dung sau khi quyền tài khoản thay đổi. Token của tài khoản bị khóa còn có khả năng được dùng lại sau khi mở khóa.

### Sửa đổi và lý do

1. Thêm `auth_version` cho tài khoản và refresh token bằng migration V38. JWT mới mang phiên bản này. Tăng phiên bản khi đổi mật khẩu, đổi vai trò, khóa hoặc xóa tài khoản; chỉnh sửa hồ sơ thông thường không làm mất phiên.
2. Kiểm tra phiên bản khi xác thực JWT và khi gia hạn refresh token. Nếu phiên bản cũ, từ chối token; refresh token cũ không thể lấy JWT mới để vượt qua việc thu hồi. Mở khóa hoặc đổi vai trò trở lại không phục hồi phiên cũ.
3. Token trước migration được xem là phiên bản 0, tương ứng dữ liệu migration mặc định. Sau thay đổi bảo mật đầu tiên, chúng bị thu hồi như các token khác. Chữ ký, issuer, loại token và thời hạn vẫn được kiểm tra qua decoder hiện có.
4. Theo dõi JWT của từng kết nối WebSocket. Kiểm tra tài khoản/phiên bản và thời hạn trước các thao tác STOMP và trước mỗi nội dung gửi xuống client. Khi không còn hợp lệ, bỏ nội dung và đóng kết nối. Chỉ kiểm tra lúc SUBSCRIBE sẽ không bảo vệ các subscription đã tạo từ trước, vì vậy kiểm tra outbound là bắt buộc.
5. Đặt lịch đóng kết nối tại thời điểm token hết hạn, kể cả khi client không gửi thêm thao tác. Hủy tác vụ khi kết nối kết thúc để tránh giữ dữ liệu phiên không cần thiết.
6. Frontend dừng reconnect bằng token cũ khi socket bị đóng theo chính sách xác thực, rồi sử dụng chung một yêu cầu refresh với HTTP. Mục đích: duy trì chat khi chỉ hết hạn access token và tránh refresh đồng thời làm kích hoạt phát hiện sử dụng lại refresh token.
7. Sau đổi mật khẩu thành công, giao diện kết thúc phiên và chuyển sang đăng nhập với thông báo sử dụng mật khẩu mới. Điều này phù hợp với việc thu hồi cả access và refresh token.

### Kết quả kiểm thử

- 31 test backend của nhóm xác thực và WebSocket đạt, không có failure/error.
- Có test JWT ký thật: token mang phiên bản mới, JWT ký hợp lệ nhưng thuộc phiên bản cũ bị từ chối.
- Có test refresh token sau đổi mật khẩu, khóa/mở khóa và đổi vai trò; có test không thu hồi phiên vì thay đổi hồ sơ thông thường.
- 3 test WebSocket thật qua Tomcat và STOMP localhost đạt: ngăn subscription cũ nhận nội dung sau đổi mật khẩu; ngăn thao tác inbound sau khóa/mở khóa; đóng phiên idle khi token hết hạn. Storage tài khoản trong nhóm test này được thay bằng repository mock, không phải PostgreSQL.
- Có test từ chối outbound và đóng socket khi storage xác thực gặp lỗi; kiểm tra dọn tác vụ expiry khi đóng kết nối.
- 9 test frontend của nhóm gia hạn, vòng đời chat, phiên đăng nhập và trang hồ sơ đạt. TypeScript đạt.
- Toàn bộ 481 file Java chính và 75 file Java test biên dịch thành công. Bổ sung test PostgreSQL cho access/refresh token sau mở khóa và access token sau đổi mật khẩu.

## 3. Tác động triển khai và giới hạn kiểm chứng

- Người dùng cần đăng nhập lại sau đổi/đặt lại mật khẩu, thay đổi vai trò hoặc khóa/mở khóa tài khoản. Việc tăng phiên bản xác thực tự nó không xóa hồ sơ, đặt sân hoặc lịch sử; thao tác xóa tài khoản vẫn theo luồng hiện có.
- Kết nối idle có quyền đã bị thu hồi có thể còn mở đến lúc hết hạn; mọi nội dung inbound/outbound tiếp theo đều được kiểm tra và từ chối trước khi xử lý/gửi dữ liệu. Đóng socket không thu hồi được nội dung đã gửi hợp lệ trước đó.
- WebSocket đọc trạng thái xác thực từ database mỗi lần kiểm tra. Cần đánh giá tải nếu có nhiều phiên và sự kiện. Khi database xác thực gặp lỗi, hệ thống từ chối và đóng phiên thay vì tiếp tục gửi dữ liệu không thể xác minh.
- Cần cập nhật tất cả backend instance và frontend cùng phiên bản để áp dụng đầy đủ cơ chế này. Không để backend cũ phục vụ song song với backend mới, vì bản cũ chưa kiểm tra phiên bản xác thực.
- Máy kiểm thử chưa có Docker: migration V37/V38, các test PostgreSQL và restore trong container Linux chưa được chạy. Test socket localhost không thay thế test migration/database. Chưa triển khai hoặc chạy migration trên database thật.
- Đăng xuất một phiên hiện vẫn thu hồi refresh token của phiên đó; access token đã cấp còn tới TTL. Thu hồi riêng từng phiên và JWT khi phát hiện refresh-token replay là phạm vi còn cần rà tiếp; không thể thay bằng tăng phiên bản toàn tài khoản mà không thay đổi hành vi đăng xuất trên các thiết bị khác.
- Các commit được tạo cục bộ. Chưa push lên GitHub.

## 4. Kiểm tra tiếp: cách ly dữ liệu khi đăng xuất hoặc đổi tài khoản

### Các lỗi được xác nhận trong mã nguồn

- `AuthProvider` áp dụng kết quả refresh mà không kiểm tra người dùng đã đăng xuất hay đăng nhập phiên khác chưa. Refresh thành công trả về chậm có thể khôi phục phiên cũ; refresh thất bại có thể xóa phiên mới. Các yêu cầu khôi phục hồ sơ, cập nhật hồ sơ và đăng nhập cũng có cùng vấn đề về thứ tự trả kết quả.
- HTTP interceptor có thể dùng refresh của phiên hiện tại để thử lại yêu cầu 401 thuộc phiên trước. Với yêu cầu ghi, điều này có thể thực hiện ý định của tài khoản A bằng thông tin xác thực của tài khoản B.
- Đăng xuất chờ máy chủ trả lời rồi mới xóa dữ liệu cục bộ. Cache dùng chung chưa được xóa đầy đủ và state của màn hình có thể tồn tại qua lần đổi tài khoản.
- Chỉ xóa cache chưa đủ: mutation đang chờ vẫn có callback. Ví dụ, khi thao tác thả cảm xúc thất bại, callback khôi phục snapshot bài viết có thể đưa dữ liệu phiên cũ trở lại cache đã xóa. Thao tác đang chờ chuẩn bị hoặc chờ mạng cũng cần kiểm tra phiên trước khi gửi.
- Các callback nội dung/lỗi của kết nối chat đã đóng chưa kiểm tra việc kết nối đã bị thay thế, nên sự kiện đến muộn có thể cập nhật cache hoặc giao diện.

### Sửa đổi và lý do bảo mật

1. Thêm số thế hệ phiên ở frontend. Mỗi yêu cầu HTTP được gắn với thế hệ tại lúc gửi; kết quả và lỗi của thế hệ cũ bị hủy. Kiểm tra lại trước khi thử lại yêu cầu để tránh sử dụng token của tài khoản khác. Số này chỉ là cơ chế cách ly phía trình duyệt, không thay thế `auth_version` của backend.
2. Giới hạn refresh dùng chung trong từng thế hệ phiên. Refresh cũ hoàn tất không được ghi token, xóa phiên mới hoặc làm mất promise refresh mới. Gia hạn thông thường trong cùng phiên vẫn dùng một yêu cầu và giữ cache.
3. Kiểm tra thế hệ trước khi áp dụng kết quả đăng nhập mật khẩu/Google, khôi phục hồ sơ và tải lại hồ sơ. Kết quả thuộc phiên đã bị thay thế không cập nhật tài khoản đang dùng.
4. Đăng xuất gửi yêu cầu thu hồi với token hiện tại rồi xóa token, cache query/mutation và state giao diện ngay. Đăng nhập thành công tạo lại các màn hình để bản nháp, nội dung chat và state cũ không đi sang phiên mới. Kết quả logout trả chậm không xóa phiên đăng nhập sau đó.
5. Dùng `useSessionMutation` cho các hook ghi dữ liệu hiện có: kiểm tra phiên trước/sau thao tác bất đồng bộ, từ chối thao tác đang chờ mạng nếu phiên đã đổi, bỏ callback thành công/thất bại/kết thúc của phiên cũ. Hai luồng chuẩn bị dữ liệu lạc quan của chat và cảm xúc bài viết còn kiểm tra ngay sau bước chờ, trước khi sửa cache.
6. Bỏ sự kiện từ kết nối chat đã được dọn hoặc thuộc thế hệ phiên cũ, kể cả khoảng thời gian React chưa chạy bước dọn kết nối; hủy các bộ đếm trạng thái đang nhập khi cây giao diện được tạo lại.

### Kiểm chứng của đợt tiếp tục

- Chạy toàn bộ test frontend tại thời điểm kiểm tra chính: 36 file, 131 test đều đạt.
- Sau khi bổ sung test snapshot cảm xúc bài viết và kiểm tra phiên trong callback socket, chạy lại 4 file liên quan: 19 test đạt. Có 2 test mới ngoài lượt toàn bộ phía trên; không cộng 19 vào 131 vì các test còn lại trùng nhau.
- Kiểm tra TypeScript sau thay đổi cuối cùng: đạt.
- Các test tạo tình huống trả lời chậm có kiểm soát: refresh thành công sau logout; refresh thất bại sau đăng nhập tài khoản khác; login mật khẩu/Google và hồ sơ trả chậm; logout chưa xong nhưng người dùng đã đăng nhập lại; HTTP 200/401/403 cũ; thử lại yêu cầu ghi; thao tác ghi chờ mạng; callback khôi phục cache và sự kiện socket cũ.
- Có kiểm tra chiều hợp lệ: refresh trong cùng phiên giữ cache/bản nháp; yêu cầu 401 được thử lại đúng token cùng phiên; phản ứng bài viết thất bại trong cùng phiên vẫn khôi phục snapshot.
- Test dùng jsdom, adapter HTTP và phản hồi giả lập để kiểm soát thứ tự; chưa chạy E2E qua trình duyệt với backend thật. Không cần Docker cho các kiểm tra frontend này.

### Tác động và giới hạn

- Đăng xuất hoặc đăng nhập phiên khác sẽ xóa dữ liệu tạm trên giao diện, bao gồm bản nháp chưa gửi; dữ liệu đã lưu ở backend không bị xóa bởi việc dọn cache.
- Yêu cầu đã tới máy chủ có thể đã thực hiện thành công trước khi người dùng đăng xuất. Bỏ kết quả phía frontend không hoàn tác giao dịch máy chủ; các thao tác quan trọng vẫn dựa vào phân quyền và kiểm tra phiên của backend.
- Phạm vi này bảo vệ chuyển phiên trong cùng tab. Không bổ sung cơ chế thu hồi access token riêng từng thiết bị khi logout; giới hạn TTL đã nêu ở mục 3 vẫn còn.
- Đợt này chỉ sửa frontend và báo cáo, không thêm migration hoặc thay đổi hợp đồng API.

## 5. Kiểm tra tiếp: giới hạn tài nguyên chat thời gian thực

### Vấn đề và lý do sửa

- `ChatTypingService` chỉ bỏ qua sự kiện gửi quá nhanh sau khi đã kiểm tra tài khoản, hội thoại, thành viên và quyền nhắn tin. Việc giảm số sự kiện typing phát ra chưa giới hạn số lần truy vấn database khi client gửi dồn khung STOMP.
- Khung STOMP tiếp tục đi qua xác thực tài khoản, nhưng trước đó chưa có quota khung trên kết nối. Presence, SUBSCRIBE hoặc các lệnh khác có thể được gửi dồn để tăng tải dù người dùng không gửi tin nhắn qua HTTP.
- Danh sách destination hợp lệ giới hạn tên hàng đợi nhưng chưa giới hạn số lần đăng ký bằng các ID khác nhau. Nhiều subscription có thể nhân số bản sao sự kiện và số lần kiểm tra xác thực outbound.
- Dịch vụ theo dõi phiên chưa đặt trần số kết nối hoặc thời hạn xác thực riêng. Socket chưa gửi STOMP CONNECT cũng giữ tài nguyên; tài khoản hợp lệ có thể mở nhiều phiên đồng thời.

### Sửa đổi thực hiện

1. Thêm interceptor giới hạn khung trước JWT decoder, truy vấn tài khoản và phân quyền destination. Mặc định tối đa 120 khung/10 giây/kết nối, tính cả heartbeat. DISCONNECT được cho qua để dọn phiên. Vượt giới hạn thì đóng socket với mã 1013.
2. Giới hạn 4 lần đăng ký subscription trên vòng đời một kết nối; từ chối ID trống, quá 128 ký tự hoặc trùng ID còn hoạt động. UNSUBSCRIBE không hoàn lại ngân sách, tránh chuỗi đăng ký/hủy xử lý đan xen trong broker vượt trần. Frontend hiện dùng 2 subscription cho sự kiện và lỗi nên không cần sửa giao thức frontend.
3. Chỉ cho một STOMP CONNECT trên mỗi kết nối. CONNECT lặp bị từ chối trước khi giải mã token và đọc database lần nữa. Thông báo lỗi không đính kèm khung gốc hoặc bearer token.
4. Dùng semaphore để giữ trần 2.000 kết nối được theo dõi trên một backend khi nhiều luồng mở kết nối cùng lúc. Phiên bị từ chối vì hết chỗ không được cấp timer. Phiên đóng hoặc khởi tạo lỗi trả lại suất đúng một lần.
5. Giới hạn 5 kết nối đã xác thực đồng thời/tài khoản trên một backend. Bộ đếm được đồng bộ khi gắn tài khoản với phiên và dọn phiên; disconnect lặp không tăng thêm số suất.
6. Đặt lịch đóng socket chưa xác thực sau 10 giây; kiểm tra deadline trực tiếp để scheduler chạy chậm không kéo dài thời hạn. Xác thực thành công hủy timer chờ xác thực và thay bằng timer hết hạn JWT hiện có.
7. Thêm cấu hình kiểm tra phạm vi hợp lệ; cập nhật application.yaml, hai file môi trường mẫu, Compose và hướng dẫn triển khai. Cấu hình không hợp lệ làm ứng dụng từ chối khởi động thay vì bỏ giới hạn.
8. Không giữ khóa bộ đếm dùng chung giữa các tài khoản khi thực hiện I/O đóng socket vượt giới hạn. Một kết nối đóng chậm không được làm các tài khoản khác phải chờ để xác thực; có test đồng thời cho trường hợp này.

### Điều chỉnh hạ tầng kiểm thử

- Tạo mock repository/JWT decoder bằng classloader của test thay vì classloader webapp tạm của Tomcat, tránh mock được tái sử dụng sau khi webapp cũ đã bị hủy. Thay đổi này chỉ nằm trong test, không thay decoder hoặc repository của ứng dụng.
- Test socket chưa xác thực kiểm tra nhận mã đóng 1008 đúng thời gian chờ, sau đó chờ có giới hạn để trạng thái socket chuyển hẳn sang đóng. Tomcat gọi callback đóng trước bước cập nhật trạng thái CLOSED, nên kiểm tra `isOpen()` ngay khi callback chạy có thể thất bại ngẫu nhiên. Vẫn kiểm tra socket thực sự đóng và không truy vấn tài khoản.
- Tham chiếu trình tự đóng: [Tomcat 11.0.22 WsSession.onClose/isOpen](https://github.com/apache/tomcat/blob/11.0.22/java/org/apache/tomcat/websocket/WsSession.java).

### Kết quả kiểm chứng cuối đợt

- Lượt chạy hoàn tất ngày 08/10/2026: **32 test đạt, 0 failure, 0 error, 0 skipped; BUILD SUCCESS**. Gồm `ChatTransportLimitsTests` (14), `ChatSessionSecurityTests` (4), `ChatWebSocketSecurityTests` (5), `ChatSessionRevocationTransportTests` (6) và `ChatPresenceServiceTests` (3).
- 6 test transport dùng WebSocket/STOMP thật qua Tomcat localhost, repository và JWT decoder là mock. Kiểm tra ngăn phiên cũ nhận/gửi sau đổi mật khẩu hoặc khóa/mở khóa, đóng phiên hết hạn JWT, đóng kết nối chưa xác thực, giới hạn subscription và chặn gửi dồn trước controller.
- Test giới hạn kiểm tra chặn trước truy vấn xác thực, heartbeat, cửa sổ quota, CONNECT lặp, ID subscription không hợp lệ, UNSUBSCRIBE không đặt lại ngân sách, deadline khi scheduler chậm, giải phóng suất đúng một lần, mở kết nối đồng thời và socket đóng chậm không khóa tài khoản khác.
- Đã biên dịch 483 file Java chính và 76 file Java test sau thay đổi; `git diff --check` đạt. Cảnh báo cấu hình sai trong test là trường hợp cố ý kiểm tra ứng dụng từ chối khởi động.
- Đây là nhóm test mục tiêu, không phải toàn bộ backend suite. Chưa chạy test PostgreSQL/Docker, kiểm thử tải lớn hoặc triển khai thực tế. Đợt này không sửa frontend.

### Tác động vận hành và giới hạn

- Mở quá 5 tab/thiết bị chat đồng thời trên một backend có thể khiến kết nối mới bị từ chối. Có thể chỉnh biến môi trường theo nhu cầu đã kiểm thử; không thay thế các phiên đang mở để nhận phiên mới.
- Mã đóng 1013 dùng cho giới hạn tài nguyên để frontend không chạy refresh token như khi nhận mã 1008 do chính sách xác thực. Frontend hiện tự kết nối lại với thời gian chờ tăng dần.
- Quota khung chạy theo cửa sổ trên từng kết nối; có thể có burst sát ranh giới cửa sổ. Reconnect tạo ngân sách mới. Đây không phải bảo vệ DDoS hoàn chỉnh: vẫn cần quota handshake theo nguồn và giới hạn kết nối ở proxy/hạ tầng.
- Giới hạn chạy trong bộ nhớ từng backend, không phân tán giữa nhiều replica. Hướng dẫn dự án vẫn yêu cầu một replica khi dùng simple broker và presence trong bộ nhớ.
- Không có migration mới, không thay đổi tài khoản admin hoặc dữ liệu đặt sân. Chưa triển khai lên máy chủ; cấu hình Compose chưa được chạy bằng Docker tại máy kiểm thử.
