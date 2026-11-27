# Đặc tả Tính năng: Hủy vé và Hoàn tiền tự động

**Thư mục tính năng**: `001-ticket-cancellation-refund`

**Ngày tạo**: 2026-11-27

**Trạng thái**: Bản nháp (Draft)

**Đầu vào**: Mô tả từ người dùng: "Xây dựng tính năng Hủy vé và Hoàn tiền tự động cho hệ thống Bus Ticket Booking (trả lời và viết toàn bộ tài liệu bằng tiếng Việt): 1. Chính sách hủy vé theo thời gian trước giờ khởi hành (trip.departureTime): từ 24 giờ trở lên hoàn 100% giá vé; từ 4 đến dưới 24 giờ hoàn 70% (phí hủy 30%); dưới 4 giờ hoặc vé đã CHECKED_IN thì chặn không cho khách tự hủy. 2. Khi khách hủy vé đã thanh toán (PAID), hiển thị hộp thoại xác nhận nêu rõ số tiền dự kiến hoàn, cho nhập lý do hủy và thông tin tài khoản nhận hoàn, nhả ghế trống ngay lập tức, chuyển trạng thái vé sang CANCELLED và trạng thái thanh toán sang REFUND_PENDING. Vé chưa thanh toán (PENDING) khi hủy thì nhả ghế và mức hoàn bằng 0. 3. Bổ sung màn hình duyệt hoàn tiền cho EMPLOYEE và ADMIN để xem danh sách vé REFUND_PENDING và bấm xác nhận đã hoàn tiền (chuyển sang REFUNDED). 4. Cập nhật công thức thống kê Doanh thu thực trên Admin Dashboard bằng Tổng tiền vé đã thanh toán trừ Tổng số tiền hoàn trả."

## Clarifications

### Session 2026-11-28

- Q: Trong công thức Doanh thu thực trên Admin Dashboard, "Tổng số tiền hoàn trả" tính cả vé đang chờ hoàn (`REFUND_PENDING`) hay chỉ tính vé đã hoàn (`REFUNDED`)? → A: Tính gộp cả vé `REFUND_PENDING` và `REFUNDED` (Doanh thu thực giảm ngay khi khách hủy; Dashboard vẫn hiển thị tách biệt số tiền chờ hoàn và đã hoàn để đối soát).
- Q: Khi khách hàng hủy vé đã thanh toán (`PAID`), thông tin tài khoản nhận hoàn tiền nên nhập theo các trường tách biệt hay một ô văn bản tự do duy nhất? → A: Tách thành 3 trường bắt buộc rõ ràng: Tên ngân hàng, Số tài khoản và Tên chủ tài khoản.
- Q: Khi Nhân viên (`EMPLOYEE`) hoặc Quản trị viên (`ADMIN`) hủy vé đã thanh toán (`PAID`) theo nghiệp vụ vận hành, chính sách hoàn tiền và giới hạn 4 giờ nên áp dụng như thế nào? → A: `EMPLOYEE`/`ADMIN` vẫn hủy được vé chưa `CHECKED_IN` ở mọi mốc thời gian; mức hoàn tính tự động theo chính sách (≥ 24h: 100%, 4–<24h: 70%, < 4h: 0% và không chuyển `REFUND_PENDING`).
- Q: Khi Nhân viên (`EMPLOYEE`) hoặc Quản trị viên (`ADMIN`) bấm xác nhận đã hoàn tiền (`REFUNDED`), hệ thống có cần cho nhập thêm mã giao dịch chuyển khoản hoặc ghi chú hoàn tiền hay chỉ cần xác nhận nhanh? → A: Có ô nhập ghi chú / mã giao dịch hoàn tiền dạng tùy chọn (không bắt buộc, tối đa 255 ký tự), kèm tự động lưu người xác nhận và thời điểm hoàn tiền.

## Kịch bản Người dùng & Kiểm thử *(bắt buộc)*

### Kịch bản 1 - Khách hàng tự hủy vé theo chính sách thời gian và nhận mức hoàn dự kiến (Ưu tiên: P1)

Khách hàng (`CUSTOMER`) xem danh sách vé đã đặt của mình và chủ động yêu cầu hủy vé trước chuyến đi. Hệ thống tự động kiểm tra trạng thái vé và khoảng thời gian còn lại trước giờ khởi hành để xác định khách có được phép tự hủy hay không và áp dụng đúng mức hoàn tiền: hoàn 100% giá vé khi hủy trước từ 24 giờ trở lên; hoàn 70% giá vé (phí hủy 30%) khi hủy trước từ 4 giờ đến dưới 24 giờ; chặn tự hủy khi còn dưới 4 giờ trước giờ khởi hành hoặc vé đã soát vé/lên xe (`CHECKED_IN`).

Đối với vé đã thanh toán (`PAID`) đủ điều kiện hủy, khách hàng nhìn thấy hộp thoại xác nhận nêu rõ số tiền dự kiến hoàn, mức phí hủy áp dụng, đồng thời nhập lý do hủy và thông tin tài khoản nhận hoàn tiền. Khi khách xác nhận, ghế ngồi được giải phóng thành ghế trống ngay lập tức, vé chuyển sang trạng thái đã hủy (`CANCELLED`) và trạng thái thanh toán chuyển sang chờ hoàn tiền (`REFUND_PENDING`). Đối với vé chưa thanh toán (`PENDING`), khi khách xác nhận hủy, ghế ngồi được giải phóng ngay lập tức với số tiền hoàn bằng 0 đồng và không phát sinh yêu cầu hoàn tiền.

**Lý do ưu tiên**: Đây là luồng nghiệp vụ cốt lõi mang lại giá trị trực tiếp cho hành khách và nhà xe: minh bạch chính sách hoàn tiền, giải phóng ghế trống tức thì để bán lại cho hành khách khác và giảm thiểu khiếu nại.

**Kiểm thử độc lập**: Có thể kiểm thử độc lập bằng tài khoản khách hàng sở hữu các vé ở nhiều mốc thời gian trước giờ khởi hành (≥ 24 giờ, từ 4 đến dưới 24 giờ, dưới 4 giờ) và nhiều trạng thái (`PAID`, `PENDING`, `CHECKED_IN`), kiểm tra hiển thị hộp thoại xác nhận, lưu lý do/tài khoản nhận hoàn, trạng thái vé sau hủy và việc ghế trống lại ngay trên sơ đồ chuyến xe.

**Kịch bản nghiệm thu**:

1. **Cho trước** khách hàng sở hữu một vé đã thanh toán (`PAID`) giá 200.000đ có thời điểm khởi hành còn từ 24 giờ trở lên, **Khi** khách bấm hủy vé, xem hộp thoại xác nhận hiển thị số tiền dự kiến hoàn 200.000đ (100%, phí hủy 0%), nhập lý do hủy và thông tin tài khoản nhận hoàn rồi bấm xác nhận, **Thì** ghế đó trở thành ghế trống ngay lập tức, trạng thái vé chuyển sang `CANCELLED`, trạng thái thanh toán chuyển sang `REFUND_PENDING`, số tiền hoàn được ghi nhận là 200.000đ cùng đầy đủ lý do hủy và thông tin tài khoản nhận hoàn.
2. **Cho trước** khách hàng sở hữu một vé đã thanh toán (`PAID`) giá 200.000đ có thời điểm khởi hành còn từ 4 giờ đến dưới 24 giờ, **Khi** khách bấm hủy vé, xem hộp thoại xác nhận hiển thị số tiền dự kiến hoàn 140.000đ (70%, phí hủy 30% tương ứng 60.000đ), nhập lý do hủy và thông tin tài khoản nhận hoàn rồi bấm xác nhận, **Thì** ghế đó trở thành ghế trống ngay lập tức, trạng thái vé chuyển sang `CANCELLED`, trạng thái thanh toán chuyển sang `REFUND_PENDING` và số tiền hoàn được ghi nhận là 140.000đ.
3. **Cho trước** khách hàng sở hữu một vé chưa thanh toán (`PENDING`) chưa bị hủy và còn trong thời hạn, **Khi** khách bấm hủy vé, xem xác nhận mức hoàn bằng 0 đồng (không bắt buộc nhập thông tin tài khoản nhận hoàn) và bấm xác nhận, **Thì** ghế đó trở thành ghế trống ngay lập tức, trạng thái vé chuyển sang `CANCELLED`, số tiền hoàn ghi nhận bằng 0 và trạng thái thanh toán không chuyển sang `REFUND_PENDING`.
4. **Cho trước** khách hàng sở hữu một vé còn dưới 4 giờ trước giờ khởi hành (bao gồm cả trường hợp chuyến xe đã khởi hành), **Khi** khách mở danh sách vé hoặc cố thực hiện thao tác hủy vé, **Thì** hệ thống chặn không cho khách tự hủy, hiển thị thông báo rõ ràng rằng không thể tự hủy trong vòng 4 giờ trước giờ khởi hành, đồng thời giữ nguyên trạng thái vé và ghế.
5. **Cho trước** khách hàng sở hữu một vé đã ở trạng thái đã lên xe/soát vé (`CHECKED_IN`), **Khi** khách xem vé hoặc cố thực hiện thao tác hủy vé, **Thì** hệ thống chặn không cho khách tự hủy, hiển thị thông báo vé đã check-in không thể hủy và giữ nguyên dữ liệu vé.
6. **Cho trước** khách hàng đang hủy một vé đã thanh toán (`PAID`) có số tiền hoàn lớn hơn 0, **Khi** khách bỏ trống thông tin tài khoản nhận hoàn tiền và bấm xác nhận, **Thì** hệ thống ngăn gửi yêu cầu hủy và hướng dẫn khách nhập đầy đủ thông tin tài khoản nhận hoàn.
7. **Cho trước** một khách hàng A cố gửi yêu cầu xem thông tin hoàn hoặc hủy vé thuộc quyền sở hữu của khách hàng B, **Khi** yêu cầu được gửi đi, **Thì** hệ thống từ chối truy cập và không làm thay đổi trạng thái vé của khách hàng B.

---

### Kịch bản 2 - Nhân viên và Quản trị viên duyệt xác nhận hoàn tiền (Ưu tiên: P2)

Nhân viên (`EMPLOYEE`) và Quản trị viên (`ADMIN`) mở màn hình quản lý duyệt hoàn tiền để xem danh sách các vé đang chờ hoàn tiền (`REFUND_PENDING`). Màn hình hiển thị đầy đủ thông tin cần thiết cho việc đối soát và chuyển khoản gồm mã vé, hành khách, thông tin chuyến xe, thời điểm hủy, lý do hủy, thông tin tài khoản nhận hoàn của khách và số tiền cần hoàn. Sau khi hoàn tất chi trả cho khách hàng, nhân viên hoặc quản trị viên bấm xác nhận đã hoàn tiền để chuyển trạng thái thanh toán của vé sang đã hoàn tiền (`REFUNDED`).

**Lý do ưu tiên**: Hoàn tất khép kín vòng đời tài chính của vé bị hủy, giúp bộ phận vận hành quản lý tập trung các khoản cần chi trả cho khách và giúp khách hàng theo dõi được khi nào tiền đã hoàn xong.

**Kiểm thử độc lập**: Có thể kiểm thử độc lập bằng các tài khoản `EMPLOYEE`, `ADMIN` và `CUSTOMER` trên tập vé gồm vé `REFUND_PENDING`, `REFUNDED` và `PAID`; kiểm tra hiển thị danh sách, lọc/tìm kiếm, thao tác xác nhận hoàn tiền thành công, chống xác nhận trùng và phân quyền truy cập.

**Kịch bản nghiệm thu**:

1. **Cho trước** hệ thống có các vé đã thanh toán bị hủy ở trạng thái `REFUND_PENDING`, **Khi** người dùng đăng nhập bằng vai trò `EMPLOYEE` hoặc `ADMIN` và mở màn hình duyệt hoàn tiền, **Thì** hệ thống hiển thị đầy đủ danh sách các vé `REFUND_PENDING` kèm mã vé, tên và số điện thoại hành khách, tuyến đường, giờ khởi hành, số ghế, giá vé gốc, số tiền hoàn, lý do hủy, thông tin tài khoản nhận hoàn và thời điểm hủy.
2. **Cho trước** nhân viên (`EMPLOYEE`) hoặc quản trị viên (`ADMIN`) đang xem một vé `REFUND_PENDING` trên màn hình duyệt hoàn tiền, **Khi** bấm nút xác nhận đã hoàn tiền, tùy chọn nhập thêm mã giao dịch chuyển khoản/ghi chú hoàn tiền (hoặc để trống) rồi đồng ý ở bước xác nhận thao tác, **Thì** trạng thái thanh toán của vé chuyển sang `REFUNDED`, hệ thống tự động ghi nhận người xác nhận, thời điểm hoàn tiền và lưu ghi chú/mã giao dịch (nếu có), đồng thời cập nhật danh sách chờ hoàn ngay lập tức.
3. **Cho trước** danh sách duyệt hoàn tiền có nhiều bản ghi ở trạng thái `REFUND_PENDING` và `REFUNDED`, **Khi** nhân viên/quản trị viên tìm kiếm theo mã vé, tên hoặc số điện thoại hành khách hoặc chuyển bộ lọc trạng thái giữa chờ hoàn và đã hoàn, **Thì** hệ thống hiển thị chính xác các vé thỏa mãn điều kiện lọc.
4. **Cho trước** một vé đã chuyển sang trạng thái `REFUNDED` hoặc chưa từng ở trạng thái `REFUND_PENDING`, **Khi** có yêu cầu xác nhận hoàn tiền cho vé đó (ví dụ do thao tác trùng lặp), **Thì** hệ thống từ chối xử lý và thông báo rõ trạng thái vé không hợp lệ để xác nhận hoàn tiền.
5. **Cho trước** người dùng đăng nhập bằng vai trò `CUSTOMER`, **Khi** cố truy cập màn hình duyệt hoàn tiền hoặc gửi yêu cầu xác nhận hoàn tiền, **Thì** hệ thống từ chối quyền truy cập.

---

### Kịch bản 3 - Quản trị viên theo dõi Doanh thu thực trên Admin Dashboard (Ưu tiên: P3)

Quản trị viên (`ADMIN`) mở màn hình Admin Dashboard để xem bức tranh tài chính chính xác của hệ thống. Thay vì tính tổng toàn bộ vé chưa hủy, hệ thống tính **Doanh thu thực** bằng **Tổng tiền vé đã thanh toán** trừ **Tổng số tiền hoàn trả**. Qua đó, doanh thu phản ánh trung thực tiền vé đã thu, phần phí hủy 30% được giữ lại đối với vé hủy trong khoảng 4 đến dưới 24 giờ, loại trừ phần tiền phải hoàn trả cho khách và không tính nhầm các vé chưa thanh toán.

**Lý do ưu tiên**: Đảm bảo số liệu báo cáo kinh doanh chính xác cho người quản trị sau khi chính sách hoàn tiền theo tỷ lệ đi vào vận hành.

**Kiểm thử độc lập**: Có thể kiểm thử độc lập bằng cách chuẩn bị tập vé mẫu gồm vé đã thanh toán chưa hủy, vé chưa thanh toán, vé đã thanh toán bị hủy hoàn 100% và vé đã thanh toán bị hủy hoàn 70%, sau đó mở Admin Dashboard và đối chiếu số liệu Doanh thu thực cùng các chỉ số cấu thành.

**Kịch bản nghiệm thu**:

1. **Cho trước** hệ thống có 1 vé `PAID` giá 200.000đ (chưa hủy), 1 vé `PENDING` giá 200.000đ (chưa thanh toán), 1 vé đã thanh toán giá 200.000đ đã hủy với mức hoàn 100% (200.000đ) và 1 vé đã thanh toán giá 200.000đ đã hủy với mức hoàn 70% (140.000đ), **Khi** Quản trị viên mở Admin Dashboard, **Thì** hệ thống hiển thị Tổng tiền vé đã thanh toán là 600.000đ, Tổng số tiền hoàn trả là 340.000đ và **Doanh thu thực** là 260.000đ.
2. **Cho trước** Admin Dashboard đang hiển thị Doanh thu thực hiện tại, **Khi** một vé `PAID` giá 300.000đ bị hủy ở mốc 4 đến dưới 24 giờ trước giờ khởi hành (hoàn 210.000đ, giữ lại phí hủy 90.000đ), **Thì** Doanh thu thực trên Admin Dashboard giảm đúng 210.000đ (phản ánh khoản phí hủy 90.000đ được giữ lại).
3. **Cho trước** hệ thống chưa có vé nào đã thanh toán hoặc tất cả vé đã thanh toán đều bị hủy hoàn 100%, **Khi** Quản trị viên mở Admin Dashboard, **Thì** Doanh thu thực hiển thị là 0đ, không hiển thị giá trị âm hay lỗi tính toán.
4. **Cho trước** hệ thống có phát sinh vé hủy hoàn tiền ở các tuyến, chuyến và ngày/tháng khác nhau, **Khi** Quản trị viên xem các bảng và biểu đồ doanh thu trên Admin Dashboard, **Thì** doanh thu theo tuyến, theo chuyến, theo ngày và theo tháng đều tuân theo cùng nguyên tắc Doanh thu thực (tiền vé đã thanh toán trừ tiền hoàn trả).

---

### Trường hợp biên

- **Đúng mốc ranh giới 24 giờ và 4 giờ**:
  - Còn đúng 24 giờ 00 phút 00 giây trước giờ khởi hành: áp dụng mức hoàn 100% ("từ 24 giờ trở lên").
  - Còn đúng 4 giờ 00 phút 00 giây trước giờ khởi hành: áp dụng mức hoàn 70% ("từ 4 đến dưới 24 giờ").
  - Còn 3 giờ 59 phút 59 giây trước giờ khởi hành: bị chặn không cho khách tự hủy ("dưới 4 giờ").
- **Chuyển mốc thời gian trong lúc khách đang mở hộp thoại xác nhận**: Khách mở hộp thoại khi còn 4 giờ 01 phút (hoặc 24 giờ 01 phút), nhưng đợi vài phút mới bấm xác nhận khiến thời điểm thực thi rơi xuống dưới 4 giờ (hoặc dưới 24 giờ). Hệ thống tính lại thời gian tại thời điểm xử lý thực tế: nếu đã dưới 4 giờ thì từ chối hủy và thông báo rõ; nếu mức hoàn thay đổi từ 100% xuống 70% thì thông báo rõ sự thay đổi mức hoàn và yêu cầu khách xác nhận lại theo mức hoàn mới trước khi hoàn tất hủy.
- **Chuyến xe đã khởi hành**: Thời điểm hiện tại lớn hơn hoặc bằng thời điểm khởi hành -> chặn khách tự hủy với thông báo chuyến xe đã khởi hành.
- **Hủy lặp hoặc vé đã hết hạn thanh toán**: Khách bấm đúp nút xác nhận hủy hoặc gửi yêu cầu hủy đối với vé đã ở trạng thái `CANCELLED` (bao gồm vé tự hủy do quá thời gian giữ ghế) -> hệ thống từ chối xử lý lặp, không ghi đè dữ liệu hủy/hoàn trước đó.
- **Hủy từng vé trong đơn đặt nhiều ghế**: Khách mua nhiều ghế trong cùng một giao dịch thanh toán nhưng chỉ chọn hủy một ghế -> chỉ hủy đúng vé đó, nhả đúng ghế đó và tính hoàn tiền trên giá của riêng vé đó; các vé khác trong cùng đơn vẫn giữ nguyên hiệu lực.
- **Hai nhân viên xác nhận hoàn tiền cùng lúc**: Hai tài khoản `EMPLOYEE`/`ADMIN` cùng bấm xác nhận đã hoàn tiền cho cùng một vé `REFUND_PENDING` -> chỉ yêu cầu đầu tiên thành công chuyển sang `REFUNDED`, yêu cầu thứ hai nhận thông báo vé đã được hoàn tiền trước đó.
- **Làm tròn số tiền hoàn 70%**: Nếu 70% giá vé tạo ra số lẻ thập phân -> số tiền hoàn được làm tròn nhất quán về số nguyên gần nhất theo đơn vị VNĐ để đảm bảo đồng nhất giữa số tiền hiển thị, số tiền chuyển khoản và thống kê doanh thu.
- **Lệch đồng hồ thiết bị người dùng**: Thiết bị khách hàng chỉnh sai giờ cục bộ không được làm sai lệch chính sách hủy; hệ thống luôn đối chiếu theo thời gian chuẩn múi giờ Việt Nam (UTC+7) của hệ thống trung tâm.

## Yêu cầu *(bắt buộc)*

### Yêu cầu chức năng

- **FR-001**: Hệ thống PHẢI tính mức hoàn tiền dựa trên khoảng thời gian còn lại từ thời điểm xử lý hủy (theo múi giờ Việt Nam UTC+7) đến thời điểm khởi hành của chuyến xe:
  - Từ 24 giờ trở lên: hoàn 100% giá vé (phí hủy 0%).
  - Từ 4 giờ đến dưới 24 giờ: hoàn 70% giá vé (phí hủy 30%).
  - Dưới 4 giờ: chặn không cho khách hàng tự hủy.
- **FR-002**: Hệ thống PHẢI chặn khách hàng (`CUSTOMER`) tự hủy vé và hiển thị lý do rõ ràng nếu vé còn dưới 4 giờ trước giờ khởi hành, chuyến xe đã khởi hành, vé đã ở trạng thái `CHECKED_IN`, hoặc vé đã ở trạng thái `CANCELLED`.
- **FR-003**: Hệ thống PHẢI chỉ cho phép khách hàng xem thông tin dự kiến hoàn tiền và thực hiện hủy đối với các vé thuộc sở hữu của chính khách hàng đó.
- **FR-004**: Khi khách hàng chọn hủy một vé đã thanh toán (`PAID`) đủ điều kiện, hệ thống PHẢI hiển thị hộp thoại xác nhận nêu rõ: thông tin vé, giá vé gốc, tỷ lệ hoàn tiền và tỷ lệ phí hủy áp dụng, số tiền dự kiến hoàn, ô nhập lý do hủy và 3 trường tách biệt cho thông tin tài khoản nhận hoàn tiền gồm: Tên ngân hàng, Số tài khoản và Tên chủ tài khoản.
- **FR-005**: Đối với vé đã thanh toán (`PAID`) có số tiền hoàn lớn hơn 0, hệ thống PHẢI kiểm tra bắt buộc khách hàng nhập đầy đủ cả 3 trường thông tin tài khoản nhận hoàn tiền không rỗng và không chỉ gồm khoảng trắng — Tên ngân hàng (2–100 ký tự), Số tài khoản (6–30 ký tự chữ/số không chứa khoảng trắng thừa) và Tên chủ tài khoản (2–100 ký tự) — đồng thời giới hạn lý do hủy tối đa 255 ký tự trước khi hoàn tất hủy vé.
- **FR-006**: Khi khách hàng xác nhận hủy vé đã thanh toán (`PAID`) hợp lệ, hệ thống PHẢI thực hiện đồng thời và toàn vẹn các cập nhật sau: giải phóng ghế về trạng thái trống ngay lập tức, chuyển trạng thái vé sang `CANCELLED`, chuyển trạng thái thanh toán sang `REFUND_PENDING`, lưu số tiền hoàn theo chính sách, lưu lý do hủy, lưu 3 trường thông tin tài khoản nhận hoàn (Tên ngân hàng, Số tài khoản, Tên chủ tài khoản) và ghi nhận thời điểm hủy.
- **FR-007**: Khi khách hàng chọn hủy vé chưa thanh toán (`PENDING`), hệ thống PHẢI hiển thị xác nhận nêu rõ số tiền hoàn bằng 0 đồng và không yêu cầu nhập thông tin tài khoản nhận hoàn; khi xác nhận, hệ thống PHẢI giải phóng ghế trống ngay lập tức, chuyển trạng thái vé sang `CANCELLED`, ghi nhận số tiền hoàn bằng 0 và không chuyển trạng thái thanh toán sang `REFUND_PENDING`.
- **FR-008**: Hệ thống PHẢI đánh giá lại điều kiện thời gian (theo đồng hồ chuẩn UTC+7 của hệ thống) và trạng thái vé ngay tại thời điểm xác nhận hủy; nếu vé không còn đủ điều kiện hủy (dưới 4 giờ, đã `CHECKED_IN` hoặc đã `CANCELLED`) thì từ chối hủy kèm thông báo rõ ràng; nếu mức hoàn tiền giảm so với mức đã hiển thị trước đó (từ 100% xuống 70%), hệ thống PHẢI thông báo mức hoàn mới để khách xác nhận lại trước khi hoàn tất hủy.
- **FR-009**: Khách hàng PHẢI xem được chi tiết sau hủy trên danh sách vé của mình gồm trạng thái vé (`CANCELLED`), trạng thái hoàn tiền (`REFUND_PENDING` hoặc `REFUNDED`), số tiền hoàn, lý do hủy, thông tin tài khoản nhận hoàn (Tên ngân hàng, Số tài khoản, Tên chủ tài khoản), thời điểm hủy/hoàn tiền và ghi chú/mã giao dịch hoàn tiền (khi có).
- **FR-010**: Hệ thống PHẢI cung cấp màn hình duyệt hoàn tiền dành cho vai trò `EMPLOYEE` và `ADMIN`, hiển thị danh sách các vé đang ở trạng thái `REFUND_PENDING` (mặc định hiển thị các vé chờ hoàn tiền) và hỗ trợ tìm kiếm theo mã vé, tên hoặc số điện thoại hành khách cũng như lọc theo trạng thái hoàn tiền (`REFUND_PENDING`, `REFUNDED`).
- **FR-011**: Màn hình duyệt hoàn tiền PHẢI hiển thị đầy đủ thông tin đối soát cho từng vé: mã vé, tên và số điện thoại hành khách, thông tin chuyến xe (tuyến, giờ khởi hành, số ghế), giá vé gốc, số tiền cần hoàn, lý do hủy, thông tin tài khoản nhận hoàn tiền tách rõ Tên ngân hàng, Số tài khoản và Tên chủ tài khoản, thời điểm hủy, trạng thái hoàn tiền; riêng các vé đã `REFUNDED` hiển thị thêm người xác nhận, thời điểm hoàn tiền và ghi chú/mã giao dịch hoàn tiền (nếu có).
- **FR-012**: Trên màn hình duyệt hoàn tiền, `EMPLOYEE` và `ADMIN` PHẢI có thể xác nhận đã hoàn tiền cho một vé đang ở trạng thái `REFUND_PENDING` qua hộp thoại xác nhận có kèm ô nhập tùy chọn (không bắt buộc, tối đa 255 ký tự) cho mã giao dịch chuyển khoản hoặc ghi chú hoàn tiền; sau khi xác nhận thành công, hệ thống PHẢI chuyển trạng thái thanh toán của vé sang `REFUNDED`, lưu ghi chú/mã giao dịch (nếu có) và tự động ghi nhận thời điểm hoàn tiền cùng người thực hiện xác nhận.
- **FR-013**: Hệ thống PHẢI từ chối yêu cầu xác nhận hoàn tiền nếu vé không ở trạng thái `REFUND_PENDING` (ví dụ đã `REFUNDED`, chưa hủy hoặc chưa thanh toán) và trả về thông báo rõ ràng cho người vận hành.
- **FR-014**: Hệ thống PHẢI tính **Doanh thu thực** trên Admin Dashboard theo công thức: `Doanh thu thực = Tổng tiền vé đã thanh toán − Tổng số tiền hoàn trả`, trong đó:
  - `Tổng tiền vé đã thanh toán` là tổng giá vé của các vé đã hoàn tất thanh toán (bao gồm các vé có trạng thái thanh toán `PAID`, `REFUND_PENDING` và `REFUNDED`; không bao gồm vé `PENDING` và vé chưa thanh toán đã hết hạn).
  - `Tổng số tiền hoàn trả` là tổng số tiền hoàn của các vé đã thanh toán bị hủy (bao gồm cả vé ở trạng thái `REFUND_PENDING` và `REFUNDED`).
- **FR-015**: Admin Dashboard PHẢI hiển thị rõ chỉ số **Doanh thu thực** kèm các chỉ số đối soát liên quan (Tổng tiền vé đã thanh toán, Tổng số tiền hoàn trả — gồm phần chờ hoàn và phần đã hoàn), đồng thời áp dụng nhất quán công thức doanh thu thực cho các thống kê doanh thu theo tuyến, theo chuyến và theo ngày/tháng.
- **FR-016**: Hệ thống PHẢI kiểm soát chặt chẽ phân quyền theo vai trò (`CUSTOMER`, `EMPLOYEE`, `ADMIN`) độc lập với giao diện người dùng cho toàn bộ chức năng: khách hàng chỉ tự hủy vé của mình; chỉ `EMPLOYEE` và `ADMIN` được xem danh sách và xác nhận hoàn tiền; chỉ `ADMIN` được xem Admin Dashboard.
- **FR-017**: Khi `EMPLOYEE` hoặc `ADMIN` hủy vé theo nghiệp vụ vận hành, hệ thống PHẢI tiếp tục chặn hủy với vé đã `CHECKED_IN`, nhưng cho phép hủy vé chưa `CHECKED_IN` ở mọi mốc thời gian và tự động tính mức hoàn theo chính sách: từ 24 giờ trở lên hoàn 100% (chuyển `REFUND_PENDING`), từ 4 giờ đến dưới 24 giờ hoàn 70% (chuyển `REFUND_PENDING`), và dưới 4 giờ hoàn 0 đồng (nhả ghế trống ngay, chuyển vé sang `CANCELLED` và không chuyển trạng thái thanh toán sang `REFUND_PENDING`).

### Thực thể chính

- **Vé (Ticket)**: Đại diện cho một chỗ ngồi được đặt trên một chuyến xe. Các thông tin nghiệp vụ chính liên quan đến tính năng này gồm: mã vé, hành khách/chủ sở hữu vé, chuyến xe, số ghế, giá vé, trạng thái vé (`PENDING_PAYMENT`, `BOOKED`, `CHECKED_IN`, `CANCELLED`), trạng thái thanh toán (`PENDING`, `PAID`, `EXPIRED`, `REFUND_PENDING`, `REFUNDED`), số tiền hoàn trả, lý do hủy, thông tin tài khoản nhận hoàn tiền (Tên ngân hàng, Số tài khoản, Tên chủ tài khoản), thời điểm hủy, thời điểm hoàn tiền, người xác nhận hoàn tiền và ghi chú/mã giao dịch hoàn tiền (tùy chọn).
- **Chuyến xe (Trip)**: Đại diện cho một lượt chạy cụ thể trên một tuyến đường, cung cấp thời điểm khởi hành dùng để xác định quyền hủy vé và tỷ lệ hoàn tiền, đồng thời quản lý tập ghế trống được cập nhật ngay khi vé bị hủy.
- **Yêu cầu hoàn tiền (gắn với Vé `REFUND_PENDING` / `REFUNDED`)**: Khung thông tin đối soát tài chính phát sinh khi vé đã thanh toán bị hủy, bao gồm số tiền cần hoàn, tỷ lệ/phí hủy đã áp dụng, lý do hủy, 3 trường thông tin tài khoản nhận hoàn do khách cung cấp (Tên ngân hàng, Số tài khoản, Tên chủ tài khoản), trạng thái duyệt hoàn, ghi chú/mã giao dịch hoàn tiền (tùy chọn) và dấu vết nhân sự xác nhận.
- **Tổng hợp Doanh thu Dashboard (Dashboard Revenue Summary)**: Dữ liệu tài chính tổng hợp cho Quản trị viên gồm Tổng tiền vé đã thanh toán, Tổng số tiền hoàn trả (phân tách chờ hoàn và đã hoàn), Doanh thu thực và số liệu doanh thu thực phân bổ theo tuyến, chuyến, ngày và tháng.

## Tiêu chí Thành công *(bắt buộc)*

### Kết quả đo lường được

- **SC-001**: 100% yêu cầu tự hủy vé của khách hàng áp dụng chính xác 3 mức chính sách theo thời gian trước giờ khởi hành (≥ 24 giờ hoàn 100%, 4 đến < 24 giờ hoàn 70%, < 4 giờ hoặc `CHECKED_IN` bị chặn), không có sai lệch số tiền hoàn hay lọt vé không đủ điều kiện.
- **SC-002**: Khách hàng có thể hoàn tất quy trình hủy vé (xem dự kiến hoàn tiền, nhập lý do và thông tin tài khoản nhận hoàn, xác nhận hủy) trong dưới 1 phút.
- **SC-003**: 100% ghế thuộc vé vừa hủy được giải phóng thành ghế trống ngay lập tức sau khi thao tác hủy thành công, cho phép hành khách khác đặt lại mà không cần chờ nhân viên duyệt hủy.
- **SC-004**: Nhân viên (`EMPLOYEE`) hoặc Quản trị viên (`ADMIN`) có thể tìm thấy yêu cầu hoàn tiền và hoàn tất xác nhận chuyển trạng thái sang `REFUNDED` trong dưới 30 giây, với 0% trường hợp xác nhận trùng lặp hoặc duyệt nhầm vé không hợp lệ.
- **SC-005**: Số liệu **Doanh thu thực** trên Admin Dashboard khớp 100% với công thức `Tổng tiền vé đã thanh toán − Tổng số tiền hoàn trả` trong toàn bộ các tình huống đối chiếu (vé thanh toán bình thường, vé chưa thanh toán, vé hủy hoàn 100%, vé hủy hoàn 70% giữ lại 30% phí).
- **SC-006**: 100% thao tác truy cập trái thẩm quyền (khách hàng hủy vé người khác, khách hàng vào màn hình duyệt hoàn tiền hoặc xác nhận hoàn tiền, nhân viên truy cập thống kê riêng của quản trị viên) đều bị ngăn chặn.

## Giả định

- **Quyết định kế toán Doanh thu thực (đã chốt)**: `Tổng số tiền hoàn trả` tính gộp cả vé `REFUND_PENDING` và `REFUNDED` theo xác nhận tại mục Clarifications (không có bước từ chối hoàn tiền sau khi hủy hợp lệ); Admin Dashboard đồng thời hiển thị tách biệt tổng tiền chờ hoàn và tổng tiền đã hoàn để phục vụ đối soát.
- **Hình thức chi trả tiền hoàn**: Do hệ thống hiện vận hành cổng thanh toán giả lập không tự chuyển tiền ngược về ngân hàng của khách, quá trình hoàn tiền gồm 2 bước tách biệt: hệ thống tự động tính mức hoàn, nhả ghế và đưa vé vào hàng chờ `REFUND_PENDING`; sau đó `EMPLOYEE` hoặc `ADMIN` thực hiện chuyển khoản/chi trả ngoài hệ thống theo thông tin tài khoản khách cung cấp rồi xác nhận `REFUNDED` trên màn hình duyệt hoàn tiền.
- **Tính bắt buộc của trường nhập khi khách hủy vé `PAID`**: 3 trường thông tin tài khoản nhận hoàn tiền (Tên ngân hàng, Số tài khoản, Tên chủ tài khoản) là bắt buộc nhập khi hủy vé `PAID` có mức hoàn > 0; lý do hủy cho phép khách nhập tự do (nếu bỏ trống hệ thống ghi nhận lý do mặc định như "Khách hàng chủ động hủy vé").
- **Hủy từng vé trong đơn nhiều ghế**: Mỗi ghế trong một đơn đặt vé tương ứng một vé độc lập; khách hàng hủy theo từng vé riêng lẻ và mức hoàn được tính trên giá của từng vé đó.
- **Hủy vé vận hành bởi Nhân viên/Quản trị viên (đã chốt)**: Quy định chặn hủy dưới 4 giờ chỉ áp dụng cho khách hàng (`CUSTOMER`); `EMPLOYEE`/`ADMIN` được phép hủy vé chưa `CHECKED_IN` ở mọi mốc thời gian với mức hoàn tự động theo `FR-017` (dưới 4 giờ hoàn 0 đồng, không phát sinh `REFUND_PENDING`).
- **Đơn vị tiền tệ và múi giờ**: Giá vé và số tiền hoàn tính bằng VNĐ và làm tròn đến số nguyên gần nhất khi phát sinh phần thập phân (từ mức hoàn 70%); mọi phép so sánh mốc 24 giờ và 4 giờ áp dụng thống nhất theo múi giờ Việt Nam (UTC+7).
- **Tương thích với luồng hiện hành**: Các quy trình đặt vé trực tuyến, bán vé tại quầy, giữ ghế 10 phút và tự hủy vé quá hạn thanh toán, soát vé check-in và hệ thống xác thực 3 vai trò hiện có tiếp tục hoạt động bình thường, không bị gián đoạn.
