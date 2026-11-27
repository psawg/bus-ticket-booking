# Đặc tả Tính năng: Gửi Email Vé Điện Tử kèm Mã QR và Soát Vé bằng Camera QR

**Thư mục tính năng**: `002-qr-eticket-email-checkin`

**Ngày tạo**: 2026-11-28

**Trạng thái**: Bản nháp (Draft)

**Đầu vào**: Mô tả từ người dùng: "Xây dựng tính năng Gửi Email Vé Điện Tử kèm Mã QR và Soát Vé bằng Camera QR cho hệ thống Bus Ticket Booking (trả lời và viết toàn bộ tài liệu bằng tiếng Việt): 1. Mã QR vé điện tử: Mỗi vé đã thanh toán (PAID) có mã QR chứa chuỗi định dạng ngắn gọn "SGU-TICKET|<ticketCode>". Hiển thị mã QR vé điện tử để hành khách xem ngay trên trang Vé của tôi (my-tickets.html) và trên màn hình xác nhận xuất vé tại quầy POS (cho phép khách chụp lại hoặc in vé). 2. Gửi Email tự động bất đồng bộ (không làm chậm thao tác đặt/hủy vé và không làm lỗi giao dịch chính nếu gửi mail thất bại) cho 3 kịch bản: - Đặt vé thành công (cả Online sau khi PAID và bán tại quầy POS nếu có email): gửi email HTML trình bày dạng thẻ vé (mã vé, tuyến đường, giờ khởi hành, biển số xe, số ghế, giá vé, trạng thái thanh toán) kèm ảnh mã QR nhúng trực tiếp trong email (cid:qrCode). - Hủy vé thành công: gửi email thông báo mã vé đã hủy, lý do hủy, số tiền dự kiến hoàn trả và thông tin tài khoản nhận hoàn (nếu là vé PAID). - Xác nhận hoàn tiền thành công (REFUNDED): gửi email xác nhận đã chuyển hoàn kèm số tiền hoàn, thời điểm hoàn và ghi chú/mã giao dịch (nếu có). 3. Soát vé bằng Camera QR cho EMPLOYEE và ADMIN: Nâng cấp trang soát vé nhân viên hiện có với nút "Mở Camera Quét QR" (chạy trực tiếp bằng webcam laptop hoặc camera điện thoại trên trình duyệt). Khi quét mã QR (hỗ trợ cả định dạng "SGU-TICKET|<ticketCode>" lẫn mã vé thuần), hệ thống tra cứu và hiển thị nhanh thẻ thông tin vé (họ tên, SĐT, chuyến xe, số ghế, trạng thái vé và thanh toán). Nếu vé hợp lệ (BOOKED và PAID), cho phép bấm xác nhận lên xe (CHECKED_IN) hoặc bật chế độ Auto Check-in kèm âm thanh báo hiệu. Hiển thị cảnh báo đỏ rõ ràng nếu vé đã CHECKED_IN, bị CANCELLED, chưa thanh toán PENDING hoặc không tồn tại. Giữ nguyên ô tra cứu/nhập mã vé thủ công bên cạnh để dự phòng. 4. Bảo mật cấu hình: Thông tin máy chủ SMTP (host, port, username, App Password, cờ bật/tắt gửi mail thật) phải đọc hoàn toàn từ biến môi trường/.env, không hardcode trong mã nguồn và phải có chế độ an toàn khi chạy test tự động (không gửi mail thật lúc chạy mvnw test)."

## Clarifications

### Session 2026-11-28

- Q: Khi hành khách mua nhiều ghế trong cùng một đơn thanh toán (online hoặc tại quầy POS có cùng một email), hệ thống nên gửi một email gộp chứa tất cả vé và mã QR hay gửi mỗi ghế một email riêng biệt? → A: Gửi 1 email gộp cho cả đơn, bên trong có danh sách từng thẻ vé và ảnh mã QR riêng cho mỗi ghế.
- Q: Khi Nhân viên hoặc Quản trị viên quét mã QR soát vé bằng camera, hệ thống có cần tùy chọn lọc theo "Chuyến xe đang soát" để cảnh báo nếu hành khách lên nhầm chuyến không? → A: Mặc định soát mọi chuyến; bổ sung bộ lọc tùy chọn "Chuyến đang soát" — khi chọn chuyến cụ thể mà quét phải vé của chuyến khác thì cảnh báo đỏ "Vé thuộc chuyến khác" và chặn Auto Check-in.
- Q: Ngoài việc tự động gửi email ở 3 thời điểm, hệ thống có cần bổ sung nút "Gửi lại email vé điện tử" cho vé đã thanh toán (`PAID`) hay không? → A: Có, bổ sung nút "Gửi lại email vé" cho vé `PAID` chưa bị hủy (dành cho chủ vé và `EMPLOYEE`/`ADMIN`), kèm giới hạn chống gửi lặp trong 60 giây.
- Q: Email thông báo hủy vé nên được gửi cho những trường hợp hủy nào trong hệ thống? → A: Gửi khi khách hàng hoặc nhân viên/quản trị viên chủ động hủy vé (cả vé `PAID` lẫn `PENDING`), không gửi cho đơn tự hết hạn 10 phút giữ ghế (`EXPIRED`).

## Kịch bản Người dùng & Kiểm thử *(bắt buộc)*

### Kịch bản 1 - Hành khách và nhân viên quầy xem, chụp và in vé điện tử kèm mã QR (Ưu tiên: P1)

Mỗi vé đã thanh toán (`PAID`) và còn hiệu lực đều gắn với một mã QR vé điện tử duy nhất mang chuỗi định dạng ngắn gọn `"SGU-TICKET|<mã vé>"`. Khách hàng (`CUSTOMER`) vào màn hình **Vé của tôi** có thể mở thẻ vé điện tử kèm mã QR rõ nét để chụp ảnh màn hình hoặc in vé xuất trình khi lên xe. Tương tự, khi nhân viên (`EMPLOYEE`) hoặc quản trị viên (`ADMIN`) hoàn tất bán vé tại quầy (POS), hệ thống hiển thị ngay màn hình xác nhận xuất vé gồm thẻ vé điện tử và mã QR cho từng ghế vừa bán để hành khách chụp lại hoặc nhân viên in vé giấy ngay tại quầy.

**Lý do ưu tiên**: Là phần giá trị nền tảng cho trải nghiệm không giấy tờ — hành khách có ngay mã QR chuẩn hóa cho vé đã mua để xuất trình khi lên xe, hoạt động độc lập trước cả khi kích hoạt email hay camera soát vé.

**Kiểm thử độc lập**: Có thể kiểm thử độc lập bằng tài khoản `CUSTOMER` (mở xem và in thẻ vé QR trên danh sách vé của tôi cho vé `PAID`, xác minh không hiện QR cho vé `PENDING` và `CANCELLED`) và tài khoản `EMPLOYEE` (bán 1 hoặc nhiều ghế tại quầy POS, xác minh màn hình xác nhận hiển thị đủ thẻ vé QR tương ứng từng ghế cùng nút in vé).

**Kịch bản nghiệm thu**:

1. **Cho trước** khách hàng sở hữu một vé đã thanh toán (`PAID`) ở trạng thái `BOOKED` (hoặc `CHECKED_IN`), **Khi** khách mở màn hình Vé của tôi và bấm xem vé điện tử (mã QR), **Thì** hệ thống hiển thị thẻ vé điện tử gồm mã vé, tuyến đường, giờ khởi hành, tên xe và biển số, số ghế, tên hành khách, trạng thái thanh toán cùng hình ảnh mã QR chứa đúng chuỗi `"SGU-TICKET|<mã vé>"`, có nút in vé và nút **"Gửi lại email vé"** (kèm giới hạn chống gửi lặp 60 giây).
2. **Cho trước** khách hàng có một vé chưa thanh toán (`PENDING`) hoặc một vé đã bị hủy (`CANCELLED`), **Khi** khách xem danh sách Vé của tôi, **Thì** hệ thống không hiển thị nút/mã QR lên xe hợp lệ cho các vé đó.
3. **Cho trước** nhân viên (`EMPLOYEE`) hoặc quản trị viên (`ADMIN`) vừa hoàn tất bán 2 ghế tại quầy bán vé (POS), **Khi** giao dịch xuất vé thành công, **Thì** màn hình xác nhận xuất vé hiển thị 2 thẻ vé điện tử kèm 2 mã QR riêng biệt đúng theo từng mã vé `"SGU-TICKET|<mã vé>"`, cho phép khách chụp lại trực tiếp hoặc nhân viên bấm in vé.
4. **Cho trước** khách hàng A cố truy cập mã QR hoặc thông tin vé điện tử của khách hàng B, **Khi** yêu cầu được gửi đi, **Thì** hệ thống từ chối truy cập.

---

### Kịch bản 2 - Nhân viên và Quản trị viên soát vé nhanh bằng Camera quét mã QR (Ưu tiên: P2)

Trên màn hình soát vé hiện có, nhân viên (`EMPLOYEE`) và quản trị viên (`ADMIN`) có thêm nút **"Mở Camera Quét QR"** hoạt động trực tiếp bằng webcam máy tính hoặc camera điện thoại ngay trên trình duyệt, đặt song song với ô tra cứu/nhập mã vé thủ công dự phòng. Khi hướng camera vào mã QR vé của hành khách (chấp nhận cả định dạng chuẩn `"SGU-TICKET|<mã vé>"` lẫn mã vé thuần), hệ thống lập tức tra cứu và hiện thẻ thông tin vé rõ ràng. Với vé hợp lệ (`BOOKED` và `PAID`), nhân viên có thể bấm xác nhận lên xe (`CHECKED_IN`) hoặc bật chế độ **Tự động soát vé (Auto Check-in)** kèm âm thanh báo hiệu. Với vé không hợp lệ, hệ thống hiện cảnh báo màu đỏ nổi bật nêu đúng lý do và không cho check-in.

**Lý do ưu tiên**: Rút ngắn thời gian soát vé tại cửa xe, giảm tối đa sai sót nhập liệu thủ công và ngăn chặn tình trạng sử dụng lại vé đã hủy, chưa thanh toán hoặc đã check-in.

**Kiểm thử độc lập**: Có thể kiểm thử độc lập bằng tài khoản `EMPLOYEE`, `ADMIN` và `CUSTOMER` (xác minh chặn quyền `CUSTOMER`); kiểm chứng việc đọc cả 2 định dạng mã QR (`"SGU-TICKET|<mã vé>"` và mã vé thuần), thao tác check-in thủ công lẫn chế độ Auto Check-in, âm thanh phản hồi, 4 trạng thái cảnh báo đỏ (`CHECKED_IN`, `CANCELLED`, `PENDING`, không tồn tại) và khả năng dùng ô tìm kiếm thủ công dự phòng.

**Kịch bản nghiệm thu**:

1. **Cho trước** nhân viên (`EMPLOYEE`) hoặc quản trị viên (`ADMIN`) mở màn hình soát vé và bấm **"Mở Camera Quét QR"** ở chế độ kiểm tra thủ công, **Khi** quét mã QR có nội dung `"SGU-TICKET|<mã vé>"` (hoặc mã vé thuần) của một vé hợp lệ (`BOOKED` và `PAID`), **Thì** hệ thống hiển thị thẻ thông tin vé đầy đủ (họ tên, số điện thoại, tuyến đường, giờ khởi hành, số ghế, trạng thái vé và thanh toán) cùng nút **"Xác nhận lên xe"** để chuyển vé sang `CHECKED_IN` và phát âm báo thành công.
2. **Cho trước** nhân viên bật chế độ **Tự động soát vé (Auto Check-in)** khi đang mở camera, **Khi** quét mã QR của một vé hợp lệ (`BOOKED` và `PAID`), **Thì** hệ thống tự động xác nhận chuyển vé sang `CHECKED_IN` ngay lập tức, cập nhật tên nhân viên soát vé, hiển thị thẻ xác nhận màu xanh và phát âm thanh báo hiệu thành công mà không cần bấm thêm.
3. **Cho trước** camera quét phải mã của một vé đã `CHECKED_IN` từ trước, **Khi** hệ thống tra cứu vé, **Thì** hiển thị thẻ cảnh báo màu đỏ nêu rõ vé đã được soát/lên xe trước đó (kèm tên người đã soát nếu có), phát âm báo cảnh báo và không thực hiện check-in lại.
4. **Cho trước** camera quét phải mã của một vé đã bị hủy (`CANCELLED`), một vé chưa thanh toán (`PENDING`), một vé thuộc chuyến khác khi nhân viên đang bật bộ lọc **"Chuyến đang soát"**, hoặc một mã không tồn tại trong hệ thống, **Khi** hệ thống tra cứu mã đó, **Thì** hiển thị thẻ cảnh báo màu đỏ nêu rõ nguyên nhân tương ứng (*"Vé đã bị hủy"*, *"Vé chưa thanh toán"*, *"Vé thuộc chuyến khác"*, hoặc *"Không tìm thấy vé"*), phát âm báo cảnh báo và không cho phép tự động xác nhận lên xe.
5. **Cho trước** thiết bị của nhân viên không có camera hoặc trình duyệt bị từ chối quyền sử dụng camera, **Khi** nhân viên bấm mở camera, **Thì** hệ thống hiển thị hướng dẫn thân thiện và nhân viên vẫn sử dụng ô tra cứu/nhập mã vé thủ công trên cùng màn hình bình thường.
6. **Cho trước** người dùng có vai trò `CUSTOMER` cố truy cập màn hình soát vé hoặc gửi yêu cầu tra cứu/xác nhận lên xe cho vé bất kỳ, **Thì** hệ thống từ chối quyền truy cập.

---

### Kịch bản 3 - Gửi Email tự động bất đồng bộ cho đặt vé, hủy vé, hoàn tiền và bảo mật cấu hình (Ưu tiên: P3)

Hệ thống tự động gửi email thông báo theo cơ chế **bất đồng bộ chạy nền** (không làm chậm thao tác chính và không làm lỗi giao dịch nếu dịch vụ gửi thư gặp sự cố) cho 3 mốc sự kiện quan trọng:
1. **Đặt vé thành công (`PAID`)** — cả đặt trực tuyến sau khi thanh toán xong lẫn bán tại quầy POS có nhập email: gửi email dạng thẻ vé điện tử trình bày trực quan (mã vé, tuyến đường, giờ khởi hành, biển số xe, số ghế, giá vé, trạng thái thanh toán) kèm hình ảnh mã QR hiển thị trực tiếp bên trong nội dung email.
2. **Hủy vé thành công**: gửi email thông báo mã vé đã hủy, lý do hủy, số tiền dự kiến hoàn trả và thông tin tài khoản nhận hoàn (nếu là vé đã thanh toán).
3. **Xác nhận hoàn tiền thành công (`REFUNDED`)**: gửi email xác nhận đã chuyển hoàn tiền kèm số tiền hoàn, thời điểm hoàn và ghi chú/mã giao dịch chuyển khoản (nếu có).

Toàn bộ thông số kết nối dịch vụ gửi email (máy chủ, cổng, tài khoản, mật khẩu ứng dụng và cờ bật/tắt gửi email thật) được nạp hoàn toàn từ cấu hình môi trường bên ngoài, không lưu cứng trong mã nguồn, và mặc định tắt gửi thư thật trong môi trường kiểm thử tự động.

**Lý do ưu tiên**: Nâng cao tính chuyên nghiệp và độ tin cậy của hệ thống đặt vé (hành khách luôn có bản lưu vé QR và chứng từ hủy/hoàn tiền trong hộp thư cá nhân) trong khi vẫn bảo toàn tốc độ và tính ổn định của mọi giao dịch cốt lõi.

**Kiểm thử độc lập**: Có thể kiểm thử độc lập bằng cách kích hoạt lần lượt 3 sự kiện (thanh toán online + bán POS có/không có email, hủy vé `PAID`/`PENDING`, xác nhận hoàn tiền `REFUNDED`); kiểm chứng nội dung thẻ vé và ảnh QR nhúng trong email, xác minh giao dịch chính vẫn thành công khi giả lập lỗi máy chủ email, xác minh cấu hình không lưu cứng thông tin nhạy cảm và xác minh không phát sinh gửi thư thật khi chạy bộ kiểm thử tự động.

**Kịch bản nghiệm thu**:

1. **Cho trước** cấu hình gửi email đang bật và hành khách hoàn tất thanh toán vé trực tuyến (`PAID`) hoặc mua vé tại quầy POS có nhập email hợp lệ, **Khi** vé được xác nhận thanh toán, **Thì** thao tác đặt vé phản hồi ngay mà không phải chờ gửi thư, đồng thời hệ thống gửi email dạng thẻ vé chứa đầy đủ mã vé, tuyến đường, giờ khởi hành, xe và biển số, số ghế, giá vé, trạng thái thanh toán và hình ảnh mã QR hiển thị trực tiếp trong email.
2. **Cho trước** một vé có địa chỉ email hành khách hợp lệ vừa bị hủy thành công, **Khi** giao dịch hủy vé hoàn tất, **Thì** hệ thống gửi email bất đồng bộ thông báo mã vé đã hủy, thông tin chuyến xe, lý do hủy; nếu là vé đã thanh toán (`PAID`), email hiển thị rõ số tiền dự kiến hoàn trả và thông tin tài khoản nhận hoàn tiền.
3. **Cho trước** một vé chờ hoàn tiền có địa chỉ email hành khách hợp lệ vừa được nhân viên/quản trị viên xác nhận hoàn tiền (`REFUNDED`), **Khi** thao tác xác nhận hoàn tất, **Thì** hệ thống gửi email bất đồng bộ xác nhận đã chuyển hoàn kèm mã vé, số tiền đã hoàn, thời điểm hoàn tiền và ghi chú/mã giao dịch (nếu có).
4. **Cho trước** máy chủ gửi email bị mất kết nối hoặc sai thông tin đăng nhập, **Khi** hành khách thanh toán vé, hủy vé hoặc nhân viên xác nhận hoàn tiền, **Thì** giao dịch chính vẫn thành công trọn vẹn, dữ liệu vé được lưu chính xác và lỗi gửi email chỉ được ghi nhận vào nhật ký vận hành.
5. **Cho trước** nhân viên bán vé tại quầy POS không nhập email hành khách (để trống), **Khi** xuất vé thành công, **Thì** hệ thống không gửi email và không báo lỗi, vẫn hiển thị thẻ vé QR trên màn hình quầy.
6. **Cho trước** hệ thống chạy ở chế độ tắt gửi email thật (hoặc đang chạy bộ kiểm thử tự động), **Khi** các sự kiện đặt vé/hủy vé/hoàn tiền diễn ra, **Thì** hệ thống không kết nối gửi thư ra mạng ngoài nhưng mọi quy trình nghiệp vụ vẫn hoàn tất bình thường.

---

### Trường hợp biên

- **Đơn đặt nhiều ghế trong cùng một lần thanh toán**: Khách đặt cùng lúc 2–4 ghế trong một giao dịch -> mỗi ghế có mã vé và mã QR riêng; trên màn hình Vé của tôi và màn hình xác nhận POS hiển thị đầy đủ từng thẻ vé QR riêng biệt, và email xác nhận đặt vé bao gồm đầy đủ thông tin cùng mã QR của tất cả các vé trong đơn để không bỏ sót ghế nào.
- **Quét cùng một mã QR liên tiếp nhiều lần trước ống kính**: Hành khách giữ màn hình điện thoại trước camera trong vài giây -> hệ thống áp dụng khoảng nghỉ ngắn chống quét trùng lặp đối với cùng một mã (ví dụ 2–3 giây) để tránh gửi yêu cầu liên tiếp và tránh chuyển ngay sang cảnh báo "đã check-in" ngay sau khoảnh khắc vừa tự động check-in thành công.
- **Quét mã QR lạ không thuộc hệ thống**: Đưa mã QR chuyển khoản ngân hàng hoặc đường link bất kỳ vào camera -> hệ thống nhận diện không khớp vé hợp lệ và hiển thị thẻ cảnh báo đỏ *"Không tìm thấy vé"*, không làm treo camera.
- **Sai khác chữ hoa/thường hoặc khoảng trắng trong mã QR**: Chuỗi quét có dạng `" sgu-ticket|sgu-ab12cd "` -> hệ thống tự chuẩn hóa bỏ khoảng trắng thừa và đối chiếu mã vé không phân biệt hoa thường.
- **Thiếu email hoặc email sai định dạng trên vé**: Bỏ qua gửi email một cách an toàn và ghi nhận thông tin nhẹ vào nhật ký vận hành, không ảnh hưởng tới kết quả giao dịch chính.
- **Email không thể mở trực tuyến ở nơi sóng yếu**: Vì hình ảnh mã QR được nhúng trực tiếp bên trong nội dung email (không trỏ ra đường dẫn ảnh bên ngoài), hành khách vẫn mở xem được mã QR ngay khi ứng dụng thư đã tải xong email mà không bị chặn tải ảnh từ máy chủ ngoài.
- **Nhân viên chuyển đổi camera trên điện thoại (camera sau / trước) hoặc đóng camera khi rời màn hình**: Khi bấm đóng camera, hệ thống giải phóng hoàn toàn thiết bị camera (tắt đèn camera) để không chiếm dụng tài nguyên.

## Yêu cầu *(bắt buộc)*

### Yêu cầu chức năng

- **FR-001**: Hệ thống PHẢI tạo mã QR cho mỗi vé đã thanh toán (`PAID`) và chưa bị hủy theo đúng chuỗi định dạng chuẩn ngắn gọn `"SGU-TICKET|<mã vé>"`.
- **FR-002**: Hệ thống PHẢI cho phép khách hàng (`CUSTOMER`) xem thẻ vé điện tử kèm hình ảnh mã QR trực tiếp trên màn hình Vé của tôi đối với các vé hợp lệ (`BOOKED` hoặc `CHECKED_IN` đã thanh toán), kèm tùy chọn in thẻ vé.
- **FR-003**: Sau khi bán vé tại quầy (POS) thành công cho 1 hoặc nhiều ghế, hệ thống PHẢI hiển thị màn hình xác nhận xuất vé gồm thẻ vé điện tử và mã QR tương ứng cho từng vé vừa bán, cho phép hành khách chụp lại hoặc nhân viên in vé ngay.
- **FR-004**: Hệ thống KHÔNG ĐƯỢC hiển thị mã QR lên xe hợp lệ đối với vé chưa thanh toán (`PENDING`) hoặc vé đã bị hủy (`CANCELLED`).
- **FR-005**: Hệ thống PHẢI thực hiện gửi toàn bộ email thông báo theo cơ chế chạy nền bất đồng bộ; mọi sự cố kết nối hoặc lỗi gửi email KHÔNG ĐƯỢC làm chậm hoặc gây lỗi cho giao dịch đặt vé, hủy vé hay xác nhận hoàn tiền.
- **FR-006**: Khi vé được xác nhận thanh toán thành công (`PAID`) — bao gồm cả đặt trực tuyến và bán tại quầy POS có địa chỉ email hợp lệ — hệ thống PHẢI gửi **1 email tổng hợp cho cả đơn đặt vé**, trình bày dạng danh sách thẻ vé điện tử cho từng ghế gồm: mã vé, họ tên hành khách, tuyến đường, thời điểm khởi hành (giờ Việt Nam UTC+7), tên xe và biển số, số ghế, giá vé, trạng thái thanh toán và hình ảnh mã QR riêng cho từng vé hiển thị trực tiếp bên trong nội dung email (không phụ thuộc liên kết ảnh bên ngoài).
- **FR-007**: Khi khách hàng hoặc nhân viên/quản trị viên **chủ động hủy vé** thành công (cả vé `PAID` lẫn `PENDING`, có địa chỉ email hợp lệ), hệ thống PHẢI gửi email thông báo gồm: mã vé đã hủy, thông tin chuyến xe, lý do hủy; nếu là vé đã thanh toán (`PAID`), bổ sung số tiền dự kiến hoàn trả và thông tin tài khoản nhận hoàn tiền đã ghi nhận. Hệ thống KHÔNG gửi email hủy vé cho các đơn tự động hủy do quá 10 phút giữ ghế (`EXPIRED`).
- **FR-008**: Khi nhân viên hoặc quản trị viên xác nhận đã hoàn tiền (`REFUNDED`) cho một vé có địa chỉ email hợp lệ, hệ thống PHẢI gửi email xác nhận gồm: mã vé, số tiền đã hoàn trả, thời điểm xác nhận hoàn tiền và ghi chú/mã giao dịch chuyển khoản (nếu có).
- **FR-009**: Khi vé không có địa chỉ email hoặc địa chỉ email không hợp lệ, hệ thống PHẢI bỏ qua việc gửi email một cách an toàn mà không làm gián đoạn giao dịch chính.
- **FR-010**: Màn hình soát vé dành cho vai trò `EMPLOYEE` và `ADMIN` PHẢI bổ sung nút **"Mở Camera Quét QR"** hỗ trợ quét trực tiếp từ webcam máy tính hoặc camera điện thoại ngay trên trình duyệt (kèm nút tắt camera giải phóng thiết bị), đồng thời giữ nguyên ô tra cứu/nhập mã vé thủ công hiện có để dự phòng.
- **FR-011**: Khi quét mã QR, hệ thống PHẢI hỗ trợ trích xuất mã vé từ cả hai định dạng `"SGU-TICKET|<mã vé>"` (không phân biệt hoa thường, loại bỏ khoảng trắng thừa) lẫn mã vé thuần (`"<mã vé>"`) để tra cứu vé tương ứng.
- **FR-012**: Ngay khi tra cứu xong mã vừa quét, màn hình soát vé PHẢI hiển thị thẻ thông tin vé nhanh gồm: mã vé, họ tên hành khách, số điện thoại, tuyến đường, giờ khởi hành, số ghế, trạng thái vé và trạng thái thanh toán.
- **FR-013**: Khi vé quét được ở trạng thái hợp lệ (`BOOKED` và `PAID`), màn hình soát vé PHẢI cho phép nhân viên bấm xác nhận lên xe (`CHECKED_IN`) trực tiếp trên thẻ kết quả, đồng thời cung cấp công tắc bật/tắt chế độ **Tự động soát vé (Auto Check-in)** để tự động chuyển sang `CHECKED_IN` ngay khi quét trúng vé hợp lệ.
- **FR-014**: Hệ thống PHẢI phát âm thanh báo hiệu phân biệt giữa soát vé thành công và cảnh báo lỗi (có thể tắt/bật), đồng thời chống quét lặp liên tiếp cùng một mã QR trong khoảng nghỉ ngắn (2–3 giây).
- **FR-015**: Hệ thống PHẢI hỗ trợ bộ lọc tùy chọn **"Chuyến đang soát"** (mặc định: tất cả các chuyến) ngay trong khu vực soát vé QR, đồng thời hiển thị thẻ cảnh báo đỏ nổi bật nêu chính xác nguyên nhân và chặn xác nhận lên xe (bao gồm chặn Auto Check-in) khi mã quét thuộc một trong các trường hợp: vé đã `CHECKED_IN`, vé đã `CANCELLED`, vé chưa thanh toán (`PENDING`), vé không thuộc chuyến đang chọn lọc (*"Vé thuộc chuyến khác"*), hoặc mã vé không tồn tại.
- **FR-016**: Khi trình duyệt bị từ chối quyền camera hoặc thiết bị không có camera, hệ thống PHẢI hiển thị thông báo hướng dẫn thân thiện và không ảnh hưởng tới chức năng tra cứu/soát vé thủ công.
- **FR-017**: Hệ thống PHẢI kiểm soát chặt chẽ phân quyền theo 3 vai trò (`CUSTOMER`, `EMPLOYEE`, `ADMIN`) độc lập với giao diện người dùng: khách hàng chỉ xem được vé điện tử/mã QR thuộc sở hữu của chính mình; chỉ `EMPLOYEE` và `ADMIN` được tra cứu vé bất kỳ và thực hiện soát vé check-in.
- **FR-018**: Toàn bộ thông tin kết nối dịch vụ gửi email (máy chủ gửi thư, cổng kết nối, tài khoản gửi, mật khẩu ứng dụng và cờ bật/tắt gửi thư thật) PHẢI được cấu hình hoàn toàn từ thiết lập môi trường bên ngoài, tuyệt đối không lưu cứng trong mã nguồn và phải được khai báo mẫu an toàn trong tệp cấu hình ví dụ của dự án.
- **FR-019**: Hệ thống PHẢI cung cấp cờ bật/tắt gửi email thật và mặc định tắt gửi email ra mạng ngoài trong môi trường kiểm thử tự động để đảm bảo không phát sinh gửi thư thật khi chạy kiểm thử.
- **FR-020**: Hệ thống PHẢI cung cấp thao tác **"Gửi lại email vé điện tử"** cho các vé đã thanh toán (`PAID`) chưa bị hủy có địa chỉ email hợp lệ (cho phép chủ sở hữu vé ở vai trò `CUSTOMER` và vai trò `EMPLOYEE`/`ADMIN` thực hiện), áp dụng cơ chế chống gửi lặp tối thiểu 60 giây cho cùng một vé và gửi bất đồng bộ giống email xác nhận đặt vé.

### Thực thể chính

- **Vé điện tử & Mã QR (E-Ticket QR)**: Biểu diễn trực quan của một vé đã thanh toán (`PAID`), gắn chặt với mã vé duy nhất thông qua chuỗi chuẩn `"SGU-TICKET|<mã vé>"`, hiển thị trên màn hình khách hàng, màn hình xác nhận bán vé tại quầy và nhúng trực tiếp trong email xác nhận đặt vé.
- **Thông báo Email (Email Notification)**: Gói thông điệp gửi bất đồng bộ cho 3 sự kiện nghiệp vụ (*Đặt vé thành công*, *Hủy vé thành công*, *Xác nhận hoàn tiền thành công*), bao gồm địa chỉ người nhận, tiêu đề tiếng Việt rõ ràng, nội dung trình bày dạng thẻ trực quan và hình ảnh mã QR nhúng (với email đặt vé).
- **Kết quả Soát vé QR (QR Check-in Scan Result)**: Dữ liệu phản hồi nhanh cho nhân viên soát vé sau khi giải mã chuỗi QR, phân loại rõ giữa trạng thái hợp lệ (cho phép lên xe) và 4 trạng thái cảnh báo đỏ (`CHECKED_IN`, `CANCELLED`, `PENDING`, không tồn tại).
- **Cấu hình Dịch vụ Email (Mail Configuration)**: Tập tham số vận hành ngoài mã nguồn gồm trạng thái bật/tắt gửi email thật, thông tin máy chủ gửi thư, cổng kết nối, địa chỉ/tài khoản gửi và mật khẩu ứng dụng.

## Tiêu chí Thành công *(bắt buộc)*

### Kết quả đo lường được

- **SC-001**: 100% vé đã thanh toán (`PAID`) hiển thị đúng mã QR theo định dạng `"SGU-TICKET|<mã vé>"` trên cả màn hình Vé của tôi và màn hình xác nhận bán vé tại quầy POS; 0% vé chưa thanh toán hoặc đã hủy hiển thị mã QR lên xe hợp lệ.
- **SC-002**: Nhân viên soát vé bằng Camera QR hoàn tất kiểm tra và xác nhận lên xe cho một hành khách trong dưới 5 giây (và dưới 2 giây ở chế độ Auto Check-in), với 100% trường hợp vé không hợp lệ (`CHECKED_IN`, `CANCELLED`, `PENDING`, không tồn tại) được cảnh báo đỏ chính xác và không bị check-in nhầm.
- **SC-003**: 100% giao dịch đặt vé, hủy vé và xác nhận hoàn tiền vẫn hoàn tất bình thường và phản hồi ngay cho người dùng ngay cả khi dịch vụ gửi email bị tắt, mất kết nối hoặc cấu hình sai.
- **SC-004**: 100% các sự kiện đặt vé `PAID`, hủy vé và xác nhận hoàn tiền `REFUNDED` (có email hợp lệ và cờ gửi thư đang bật) kích hoạt đúng loại email tương ứng đầy đủ thông tin nghiệp vụ và hình ảnh mã QR hiển thị trực tiếp trong email đặt vé.
- **SC-005**: 0% thông tin nhạy cảm của máy chủ gửi email (tài khoản thật, mật khẩu ứng dụng) xuất hiện trong mã nguồn; 0 email thật được gửi ra ngoài trong suốt quá trình chạy kiểm thử tự động.
- **SC-006**: 100% thao tác truy cập trái vai trò (khách hàng xem mã QR vé người khác hoặc gọi chức năng tra cứu/soát vé của nhân viên) đều bị ngăn chặn.

## Giả định

- **Gom nhóm email khi đặt nhiều ghế trong cùng một đơn (đã chốt)**: Khi hành khách mua nhiều ghế trong cùng một giao dịch thanh toán (online hoặc POS có cùng một email), hệ thống gửi 1 email gộp cho cả đơn kèm từng thẻ vé và ảnh mã QR riêng cho từng ghế theo `FR-006`.
- **Nguồn địa chỉ email người nhận**: Hệ thống ưu tiên lấy địa chỉ email hành khách ghi trên vé; nếu để trống với vé đặt trực tuyến thì dùng email trong hồ sơ tài khoản khách hàng; nếu cả hai đều trống (ví dụ khách mua tại quầy không cung cấp email) thì bỏ qua bước gửi email một cách im lặng.
- **Lọc chuyến khi soát vé QR (đã chốt)**: Mặc định soát được vé của mọi chuyến xe; nhân viên có thể chọn lọc một chuyến cụ thể để hệ thống tự cảnh báo đỏ và chặn Auto Check-in nếu hành khách lên nhầm chuyến theo `FR-015`.
- **Múi giờ và ngôn ngữ hiển thị**: Mọi mốc thời gian trên thẻ vé điện tử, màn hình soát vé và nội dung email sử dụng thống nhất múi giờ Việt Nam (UTC+7) và tiếng Việt có dấu đầy đủ.
- **Khoảng nghỉ chống quét lặp camera**: Mặc định hệ thống bỏ qua việc xử lý lặp lại cùng một mã QR trong vòng 2,5 giây kể từ lần quét gần nhất để bảo đảm trải nghiệm mượt mà ở cả chế độ thủ công lẫn Auto Check-in.
- **Điều kiện vận hành camera trên trình duyệt**: Camera hoạt động trực tiếp trên môi trường cục bộ hoặc kết nối bảo mật (HTTPS); trường hợp thiết bị không hỗ trợ camera hoặc từ chối quyền, ô tra cứu thủ công hiện có luôn sẵn sàng thay thế.
- **Tương thích ngược với tính năng hiện có**: Các luồng đặt vé trực tuyến, thanh toán VNPay 2.1.0 + IPN, hủy vé theo mốc 24h/4h, duyệt hoàn tiền và Admin Dashboard hiện tại tiếp tục hoạt động ổn định không bị gián đoạn.
