# Báo cáo bảo mật 15/11/2026: giới hạn bộ nhớ bộ đếm đăng nhập

**Phạm vi:** bộ đếm của POST /api/auth/login trên một backend.

- Trước sửa, bước kiểm tra số IP đang theo dõi và bước thêm/cập nhật IP vào map là hai thao tác riêng. Khi gần đầy, nhiều luồng có thể đồng thời nhận chỗ còn lại. Đây là phát hiện từ mã nguồn, không phải sự cố đã quan sát trên production.
- Sau sửa, mỗi cửa sổ giữ tối đa 10.000 khóa IP và một bộ đếm số nguyên dùng chung cho IP mới khi đầy. Chọn nhóm và cập nhật số lần dùng chung một khóa đồng bộ; xác thực mật khẩu và ghi response nằm ngoài khóa.
- Request đầu tiên của cửa sổ mới xóa các bộ đếm cũ và bắt đầu phân bổ lại chỗ. IP đã được theo dõi vẫn có hạn mức riêng khi bảng đầy. API, cấu hình hạn mức và cách xử lý context path không đổi.
- Kiểm thử: bộ đếm nhỏ kiểm tra tách quota, rollover và Retry-After; tám client đồng thời với hai chỗ và một lượt overflow chỉ được nhận tổng cộng ba lượt. Đây không phải kiểm thử hiệu năng.
- Chưa kiểm thử tải trên staging; cần đo độ trễ khi nhiều luồng cùng tranh khóa hoặc khi xóa bảng đủ 10.000 mục. Bộ đếm vẫn riêng từng backend, mất khi restart. Không thay đổi bộ đếm auth khác, proxy hay database.
- Maven offline: 20/20 test đạt (2 bộ đếm mới, 1 login filter, 2 auth filter, 15 context path), không lỗi hoặc bỏ qua. Chưa chạy toàn bộ suite.

## Đợt tiếp: bộ đếm theo endpoint xác thực và thao tác tài khoản

- Qua mã nguồn, hai cơ chế cũ đều kiểm tra sức chứa rồi mới thêm khóa. Khi hai luồng cùng thấy vị trí trống cuối cùng, map có thể vượt mức đã cấu hình. Khi đầy với các khóa còn hiệu lực, mỗi lần thử thêm khóa mới cũng quét cả map.
- Tách bộ đếm có giới hạn: quyết định tiếp nhận và cập nhật nằm trong cùng vùng đồng bộ; hàng đợi theo thời điểm hết hạn thu hồi đúng khóa mà không quét toàn bộ bảng chưa hết hạn. Mỗi khóa có một mục theo dõi hết hạn.
- Auth vẫn tính theo endpoint và IP; activity vẫn tính theo thao tác và user ID. Hai bộ đếm giữ trạng thái độc lập. Khi đầy, khóa mới bị từ chối với Retry-After 1 giây như trước; khóa cũ còn lượt vẫn dùng được. Không thay đổi hạn mức, API hay database.
- Test riêng: tám client tranh hai chỗ; các cửa sổ dài/ngắn hết hạn khác nhau; khóa đang hoạt động không bị đặt lại khi khóa khác hết hạn. Chưa benchmark tranh khóa hoặc độ trễ khi nhiều mục cùng hết hạn; đây vẫn là bảo vệ từng backend.
- Kết quả lượt này: 36/36 test liên quan đạt, không lỗi hoặc bỏ qua, Maven BUILD SUCCESS. Chưa chạy toàn bộ backend suite hoặc kiểm thử tải trên staging.

## Đợt tiếp: hợp đồng thời hạn access token

- TokenService phát JWT có thời điểm cấp (iat) và hết hạn (exp). Bổ sung validator ở decoder dùng bởi HTTP và luồng xác thực WebSocket: thiếu một trong hai hoặc exp không sau iat đều không hợp lệ.
- Validator kiểm tra cấu trúc thời hạn; Spring vẫn kiểm tra chữ ký, issuer và hạn theo đồng hồ hiện tại. Không thay đổi TTL, độ dung sai đồng hồ, refresh token, auth_version hoặc cách cấp token.
- Không coi đây là bằng chứng giả mạo chữ ký hay sự cố production. Token do hệ thống hiện tại cấp đúng hợp đồng tiếp tục hoạt động; token cũ hoặc token do bên khác ký cùng khóa nhưng thiếu timestamp sẽ không được chấp nhận.
- Test trực tiếp validator bằng đối tượng JWT giả lập cho các cặp timestamp; test hồi quy hiện có dùng token được TokenService ký và giải mã thật. Chưa chạy E2E HTTP/WebSocket trên staging.
- Maven offline: 24/24 test đạt (6 thời hạn, 9 thu hồi xác thực, 9 bảo mật phiên/chat WebSocket); không lỗi hoặc bỏ qua. Không chạy toàn bộ backend suite.

## Bảo vệ dữ liệu trong log gửi email

Khi gửi email thông báo thất bại, listener từng ghi cả exception. Thông báo lỗi SMTP có thể chứa địa chỉ người nhận hoặc chi tiết phản hồi của máy chủ mail. Cảnh báo mới chỉ ghi mã thông báo và loại exception để vận hành tra cứu. Việc chẩn đoán từ dòng log này sẽ ít chi tiết hơn.

Test hồi quy kiểm tra cả nội dung cảnh báo và exception đính kèm. Maven chạy thành công 8/8 test liên quan (1 log gửi mail, 5 phân quyền thông báo, 2 request ID). Phạm vi kiểm tra là log của listener. Chưa chạy toàn bộ backend hoặc kiểm tra log hạ tầng SMTP.

## Bảo trì Docker, backup và CI

- Giới hạn build context của backend vào Dockerfile, Maven wrapper, pom và src. Các file môi trường triển khai và dữ liệu storage bên ngoài src được loại khỏi đầu vào build.
- Database dump và archive file được ghi qua file tạm riêng trên volume backup. Chỉ công bố sau khi lệnh tạo archive trả về thành công. Hard link bảo vệ bản đã có khi tên đích trùng.
- Sửa quyền thực thi Maven wrapper trong Git cho runner Linux. Đưa kiểm thử công bố backup và khôi phục file vào workflow CI.
- Test shell tại máy phát triển đạt ở tình huống tác vụ ghi dở bị lỗi và hai tác vụ tranh một tên archive. Cả 7 test khôi phục Python đạt. Chưa chạy Docker build, backup/restore với PostgreSQL thật hoặc toàn bộ workflow trên GitHub.

## Ngăn hai lượt khôi phục file chạy đồng thời

- Một tác vụ phải tạo thành công thư mục riêng .restore-active trên volume trước khi kiểm tra và di chuyển dữ liệu. Lượt cạnh tranh dừng ngay. Workspace cũ vẫn được phát hiện và giữ lại cho vận hành.
- Lỗi khởi tạo thư mục staged/previous nay cũng đi qua xử lý dọn dẹp, cho phép chạy lại khi dọn thành công. Khi hoàn tất, dữ liệu cũ được giữ trong .restore-active/previous.
- 10/10 test khôi phục đạt trên Windows, gồm ba trường hợp mới: hai tác vụ cạnh tranh, workspace từ phiên bản cũ và thử lại sau lỗi tạo thư mục. Chưa xác minh trên Docker volume staging.

## Bảo trì trường hợp đích backup đã tồn tại

- Sửa lệnh công bố archive dùng ln -T để đích luôn được xử lý như tên file. Trước đó, đích là thư mục có thể khiến archive được đặt bên trong thư mục và tác vụ báo thành công sai.
- Thêm test từ chối đích là thư mục, bảo toàn nội dung file đã có và dọn file tạm sau khi bị từ chối. Bộ shell hiện kiểm tra cả tác vụ tạo archive bị lỗi và hai tác vụ cạnh tranh cùng tên.
- Bộ shell đạt trên Git Bash; cả 10 test restore Python đạt. Bổ sung bước CI chạy bộ shell bằng alpine:3.22 với mạng container bị tắt để kiểm tra BusyBox. Chưa chạy bước container tại máy do thiếu Docker CLI.

## Giới hạn khóa đọc và xóa file của backend

- LocalFileStorageService chỉ nhận UUID chữ thường có thể kèm đuôi do backend hỗ trợ. Trước đây đường dẫn con trong kho cũng qua kiểm tra, kể cả đường dẫn tới bản phục hồi.
- Test mới đọc và xóa bằng khóa tạo từ upload, đồng thời kiểm tra bản sao trong thư mục phục hồi vẫn nguyên khi từ chối khóa sai. Đã đối chiếu định dạng với mã tạo khóa ban đầu.
- Maven đạt 21/21 test về lưu file, vòng đời và quyền truy cập hồ sơ sân. Chưa kiểm tra dữ liệu nhập thủ công trên production hoặc chạy toàn bộ backend.

## Từ chối liên kết tượng trưng khi đọc file

Backend kiểm tra loại mục lưu trữ và mở file với NOFOLLOW_LINKS để từ chối liên kết ở tên file cuối, kể cả khi tên đó đúng định dạng UUID. Trước đây hàm đọc mặc định đi theo liên kết nếu có sẵn trên volume.

Maven chạy hai nhóm test lưu file và truy cập hồ sơ sân. 11 test đạt, gồm trường hợp thư mục có tên UUID. Một test dùng liên kết thật bị bỏ qua vì Windows thiếu quyền tạo symlink. Chưa có kết quả của test này trên Ubuntu CI.

## Cấu hình triển khai, giới hạn tần suất và kiểm tra khôi phục PostgreSQL

- Truyền thêm 16 biến giới hạn tần suất cho các thao tác xác thực và thay đổi bảo mật tài khoản. Đối chiếu đủ 45 biến và giá trị mặc định giữa Spring, Compose và hai file môi trường mẫu.
- WebSocket dùng danh sách CORS khi triển khai qua Compose và chưa đặt danh sách WebSocket riêng. Khi triển khai, các origin trong CORS vì vậy cũng áp dụng cho WebSocket theo mặc định.
- Cho phép chạy cấu hình backup khi chưa chọn archive phục hồi. Script restore kiểm tra tên archive khi thực thi và từ chối giá trị rỗng trước khi đụng tới dữ liệu.
- Sửa hướng dẫn thử phục hồi PostgreSQL sang database mới và dùng một transaction. Bổ sung bước CI tạo dữ liệu mẫu, backup bằng dịch vụ db-backup, phục hồi và so khớp giá trị. CI cũng kiểm tra cấu hình production.
- Local đã đọc thành công 4 file YAML, kiểm tra cú pháp shell của bước CI, xác nhận từ chối restore thiếu archive, chạy đạt 10 test restore file và bộ test shell backup. Máy thiếu Docker CLI nên kiểm tra vòng đời PostgreSQL và cấu hình Compose thực tế còn chờ CI.
