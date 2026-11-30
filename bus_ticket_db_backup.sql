-- Dữ liệu mẫu SGU Bus Ticket (tự nạp khi chạy docker compose lần đầu)
SET NAMES utf8mb4;

DROP TABLE IF EXISTS `notifications`;
DROP TABLE IF EXISTS `promotions`;

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;
DROP TABLE IF EXISTS `buses`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `buses` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `bus_name` varchar(255) DEFAULT NULL,
  `license_plate` varchar(255) DEFAULT NULL,
  `seat_count` int DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=11 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

LOCK TABLES `buses` WRITE;
/*!40000 ALTER TABLE `buses` DISABLE KEYS */;
INSERT INTO `buses` VALUES (1,'Phương Trang - Giường nằm','51B-123.46',40),(2,'Phương Trang - Giường nằm','51B-123.45',40),(3,'Thành Bưởi - Limousine','51B-999.99',34),(4,'Hoàng Long - Giường nằm','29B-567.89',40),(5,'Hải Vân - Limousine VIP','43B-111.22',20),(6,'Kumho Samco - Ghế ngồi','51B-333.44',30),(7,'Văn Minh - Phòng nằm VIP','51B-686.86',24),(8,'Hoa Mai - Limousine 16 chỗ','72B-024.68',16),(9,'Tâm Hạnh - Giường nằm','51B-456.78',40),(10,'Sao Việt - Cabin Đôi Sapa','29B-888.66',22);
/*!40000 ALTER TABLE `buses` ENABLE KEYS */;
UNLOCK TABLES;
DROP TABLE IF EXISTS `routes`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `routes` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `departure` varchar(255) DEFAULT NULL,
  `destination` varchar(255) DEFAULT NULL,
  `distance_km` double DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=22 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

LOCK TABLES `routes` WRITE;
/*!40000 ALTER TABLE `routes` DISABLE KEYS */;
INSERT INTO `routes` VALUES (1,'TP. Hồ Chí Minh','Đà Lạt',300.5),(2,'TP. Hồ Chí Minh','Nha Trang',430),(3,'Hà Nội','Sapa',315),(4,'Đà Nẵng','Huế',100),(5,'TP. Hồ Chí Minh','Cần Thơ',170),(6,'TP. Hồ Chí Minh','Vũng Tàu',105),(7,'TP. Hồ Chí Minh','Phan Thiết',200),(8,'Đà Nẵng','Quy Nhơn',310),(9,'Đà Lạt','TP. Hồ Chí Minh',300.5),(10,'Nha Trang','TP. Hồ Chí Minh',430),(11,'Sapa','Hà Nội',315),(12,'Huế','Đà Nẵng',100),(13,'Cần Thơ','TP. Hồ Chí Minh',170),(14,'Vũng Tàu','TP. Hồ Chí Minh',105),(15,'Phan Thiết','TP. Hồ Chí Minh',200),(16,'Quy Nhơn','Đà Nẵng',310);
/*!40000 ALTER TABLE `routes` ENABLE KEYS */;
UNLOCK TABLES;
DROP TABLE IF EXISTS `trips`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `trips` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `arrival_time` datetime(6) DEFAULT NULL,
  `departure_time` datetime(6) DEFAULT NULL,
  `price` decimal(12,2) DEFAULT NULL,
  `bus_id` bigint NOT NULL,
  `route_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FK2vg7b2xayoq4ogt2kbsot4juq` (`bus_id`),
  KEY `FKm7ci3blm9wj2k0d94chu18y7s` (`route_id`),
  CONSTRAINT `FK2vg7b2xayoq4ogt2kbsot4juq` FOREIGN KEY (`bus_id`) REFERENCES `buses` (`id`),
  CONSTRAINT `FKm7ci3blm9wj2k0d94chu18y7s` FOREIGN KEY (`route_id`) REFERENCES `routes` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=28 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

LOCK TABLES `trips` WRITE;
/*!40000 ALTER TABLE `trips` DISABLE KEYS */;
INSERT INTO `trips` VALUES (1,'2026-11-15 16:00:00.000000','2026-11-15 08:00:00.000000',250000.00,2,1),(2,'2026-11-17 07:00:00.000000','2026-11-16 22:00:00.000000',400000.00,3,2),(3,'2026-11-18 13:30:00.000000','2026-11-18 07:30:00.000000',350000.00,4,3),(4,'2026-11-20 16:30:00.000000','2026-11-20 14:00:00.000000',150000.00,5,4),(5,'2026-11-25 08:00:00.000000','2026-11-25 05:30:00.000000',180000.00,8,6),(6,'2026-11-26 05:30:00.000000','2026-11-25 21:30:00.000000',280000.00,1,1),(7,'2026-11-26 07:00:00.000000','2026-11-25 22:00:00.000000',420000.00,3,2),(8,'2026-11-27 15:30:00.000000','2026-11-27 08:00:00.000000',290000.00,2,1),(9,'2026-11-28 06:00:00.000000','2026-11-27 22:30:00.000000',360000.00,7,1),(10,'2026-11-28 10:30:00.000000','2026-11-28 07:00:00.000000',165000.00,6,5),(11,'2026-11-28 11:30:00.000000','2026-11-28 09:00:00.000000',190000.00,8,6),(12,'2026-11-29 12:30:00.000000','2026-11-29 08:30:00.000000',220000.00,9,7),(13,'2026-12-01 06:00:00.000000','2026-11-30 21:00:00.000000',410000.00,3,2),(14,'2026-12-01 13:00:00.000000','2026-12-01 07:00:00.000000',450000.00,10,3),(15,'2026-12-02 16:00:00.000000','2026-12-02 13:30:00.000000',160000.00,5,4),(16,'2026-12-03 14:00:00.000000','2026-12-03 08:00:00.000000',260000.00,9,8),(17,'2026-11-29 04:00:00.000000','2026-11-28 20:00:00.000000',260000.00,1,9),(18,'2026-12-01 05:00:00.000000','2026-11-30 21:00:00.000000',320000.00,7,9),(19,'2026-12-02 17:00:00.000000','2026-12-02 09:00:00.000000',275000.00,2,9),(20,'2026-11-28 15:00:00.000000','2026-11-28 08:00:00.000000',410000.00,3,10),(21,'2026-12-02 06:00:00.000000','2026-12-01 22:00:00.000000',400000.00,2,10),(22,'2026-11-30 04:00:00.000000','2026-11-29 20:00:00.000000',380000.00,10,11),(23,'2026-11-27 11:30:00.000000','2026-11-27 09:00:00.000000',160000.00,5,12),(24,'2026-11-28 17:00:00.000000','2026-11-28 14:00:00.000000',165000.00,6,13),(25,'2026-11-27 19:30:00.000000','2026-11-27 17:00:00.000000',190000.00,8,14),(26,'2026-11-29 19:00:00.000000','2026-11-29 15:00:00.000000',220000.00,9,15),(27,'2026-11-30 16:00:00.000000','2026-11-30 10:00:00.000000',270000.00,4,16);
/*!40000 ALTER TABLE `trips` ENABLE KEYS */;
UNLOCK TABLES;
DROP TABLE IF EXISTS `trip_reviews`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `trip_reviews` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `comment` varchar(500) DEFAULT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `rating` int NOT NULL,
  `ticket_id` bigint NOT NULL,
  `trip_id` bigint NOT NULL,
  `user_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK6vr4sa5e0iduj6ijvpfnbj5xh` (`ticket_id`),
  KEY `FKgvv40u51yfuxi3w5sedyef67v` (`trip_id`),
  KEY `FKlhes1vpw3qqmvqedk1t4gjhvl` (`user_id`),
  CONSTRAINT `FK4omlwyju4e3xwmlyi4mq75i7b` FOREIGN KEY (`ticket_id`) REFERENCES `tickets` (`id`),
  CONSTRAINT `FKgvv40u51yfuxi3w5sedyef67v` FOREIGN KEY (`trip_id`) REFERENCES `trips` (`id`),
  CONSTRAINT `FKlhes1vpw3qqmvqedk1t4gjhvl` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

LOCK TABLES `trip_reviews` WRITE;
/*!40000 ALTER TABLE `trip_reviews` DISABLE KEYS */;
/*!40000 ALTER TABLE `trip_reviews` ENABLE KEYS */;
UNLOCK TABLES;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;


/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;
DROP TABLE IF EXISTS `users`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `users` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `address` varchar(255) DEFAULT NULL,
  `cccd` varchar(20) DEFAULT NULL,
  `date_of_birth` date DEFAULT NULL,
  `department` varchar(100) DEFAULT NULL,
  `email` varchar(100) DEFAULT NULL,
  `employee_code` varchar(30) DEFAULT NULL,
  `full_name` varchar(100) NOT NULL,
  `gender` varchar(10) DEFAULT NULL,
  `password` varchar(255) NOT NULL,
  `phone` varchar(15) DEFAULT NULL,
  `role` varchar(20) NOT NULL,
  `status` varchar(20) DEFAULT NULL,
  `username` varchar(50) NOT NULL,
  `working_station` varchar(150) DEFAULT NULL,
  `google_id` varchar(64) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKr43af9ap4edm43mmtq01oddj6` (`username`),
  UNIQUE KEY `UKovh8xmu9ac27t18m56gri58i1` (`google_id`)
) ENGINE=InnoDB AUTO_INCREMENT=10 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

LOCK TABLES `users` WRITE;
/*!40000 ALTER TABLE `users` DISABLE KEYS */;
INSERT INTO `users` VALUES (1,'273 An Dương Vương, Q.5, TP.HCM','079090000001','1990-01-01','Ban Quản Trị','admin@sgu.edu.vn','QL-001','Quản Trị Viên SGU','Nam','$2a$10$/6rPulR4WRW4VePMUv315.sfNvQgz9JfmU8Ph8Q8K0l4JvNIJk7.i','0901000001','ADMIN','ACTIVE','admin','Trụ sở chính SGU',NULL),(2,'Quận Bình Thạnh, TP.HCM','079096001234','1996-05-15','Điều hành & Soát vé','staff@sgu.edu.vn','NV-001','Trần Minh Điều Hành','Nam','$2a$10$GxLO2jYE78gTRtSqXy51W.Hf4K9KkIQ2wAAlbYfmjDE/9h6bdHHzm','0901000002','EMPLOYEE','ACTIVE','nhanvien','Bến xe Miền Đông',NULL),(3,'Quận 5, TP. Hồ Chí Minh',NULL,'2002-08-20',NULL,'customer@gmail.com',NULL,'Nguyễn Văn Khách','Nam','$2a$10$ccvrRUZBec7BvObtKLMev.G3T9aJW9v0DOD1RdaPghwMvXDzXgxwe','0901000003','CUSTOMER','ACTIVE','khachhang',NULL,NULL);
/*!40000 ALTER TABLE `users` ENABLE KEYS */;
UNLOCK TABLES;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;


/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;
DROP TABLE IF EXISTS `tickets`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `tickets` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `booking_channel` varchar(20) DEFAULT NULL,
  `booking_time` datetime(6) DEFAULT NULL,
  `cancel_reason` varchar(255) DEFAULT NULL,
  `cancelled_at` datetime(6) DEFAULT NULL,
  `checked_in_by` varchar(100) DEFAULT NULL,
  `paid_at` datetime(6) DEFAULT NULL,
  `passenger_email` varchar(120) DEFAULT NULL,
  `passenger_name` varchar(100) NOT NULL,
  `passenger_phone` varchar(15) NOT NULL,
  `payment_expires_at` datetime(6) DEFAULT NULL,
  `payment_method` varchar(20) DEFAULT NULL,
  `payment_ref` varchar(50) DEFAULT NULL,
  `payment_status` varchar(25) DEFAULT NULL,
  `refund_amount` decimal(12,2) DEFAULT NULL,
  `seat_lock_key` varchar(50) DEFAULT NULL,
  `seat_number` varchar(10) NOT NULL,
  `status` varchar(25) NOT NULL,
  `ticket_code` varchar(30) NOT NULL,
  `total_price` decimal(12,2) NOT NULL,
  `trip_id` bigint NOT NULL,
  `user_id` bigint DEFAULT NULL,
  `refund_bank_name` varchar(100) DEFAULT NULL,
  `refund_account_number` varchar(30) DEFAULT NULL,
  `refund_account_holder` varchar(100) DEFAULT NULL,
  `refunded_at` datetime(6) DEFAULT NULL,
  `refunded_by` varchar(100) DEFAULT NULL,
  `refund_note` varchar(255) DEFAULT NULL,
  `gateway_transaction_no` varchar(64) DEFAULT NULL,
  `gateway_bank_code` varchar(30) DEFAULT NULL,
  `coupon_code` varchar(30) DEFAULT NULL,
  `discount_amount` decimal(12,2) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKcvl4jbu5fln08ltem9rrmtp8w` (`ticket_code`),
  UNIQUE KEY `UK3oqeqw7wla2qh8o0bl0d1a5rk` (`seat_lock_key`),
  KEY `FKbcjlnu2low7r5vfimxextqab9` (`trip_id`),
  KEY `FK4eqsebpimnjen0q46ja6fl2hl` (`user_id`),
  CONSTRAINT `FK4eqsebpimnjen0q46ja6fl2hl` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `FKbcjlnu2low7r5vfimxextqab9` FOREIGN KEY (`trip_id`) REFERENCES `trips` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=13 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

LOCK TABLES `tickets` WRITE;
/*!40000 ALTER TABLE `tickets` DISABLE KEYS */;
INSERT INTO `tickets` VALUES (1,'ONLINE','2026-11-25 21:49:04.241489',NULL,NULL,NULL,'2026-11-25 21:49:25.690672','customer@gmail.com','Nguyễn Văn Khách','0901000003','2026-11-25 21:59:04.241489','VNPAY','PAY-CAF5C9A8','REFUND_PENDING',250000.00,NULL,'B15','CANCELLED','SGU-0F6D69',250000.00,1,3,'Vietcombank','0123456789','NGUYEN VAN KHACH',NULL,NULL,NULL,'14582901','NCB',NULL,NULL),(2,'ONLINE','2026-11-25 23:00:43.436357','Khách hàng chủ động hủy vé','2026-11-25 23:01:00.388460',NULL,'2026-11-25 23:00:49.279642','customer@gmail.com','Nguyễn Văn Khách','0901000003','2026-11-25 23:10:43.436357','VNPAY','PAY-3F229F76','REFUND_PENDING',250000.00,NULL,'A14','CANCELLED','SGU-E0BA16',250000.00,1,3,'MB Bank','0987654321','NGUYEN VAN KHACH',NULL,NULL,NULL,'14583015','VNPAYQR',NULL,NULL),(3,'OFFLINE','2026-11-25 23:06:05.108699',NULL,NULL,'Trần Minh Điều Hành','2026-11-25 23:06:05.108699','','a','0901000003',NULL,'QR_BANK','POS-5BA263DC','PAID',NULL,'1_B16','B16','CHECKED_IN','SGU-70B420',250000.00,1,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL);
/*!40000 ALTER TABLE `tickets` ENABLE KEYS */;
UNLOCK TABLES;

CREATE TABLE `promotions` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `code` varchar(30) NOT NULL,
  `name` varchar(120) NOT NULL,
  `description` varchar(500) DEFAULT NULL,
  `discount_type` varchar(10) NOT NULL,
  `discount_value` decimal(12,2) NOT NULL,
  `min_order_amount` decimal(12,2) NOT NULL,
  `max_discount_amount` decimal(12,2) DEFAULT NULL,
  `starts_at` datetime(6) DEFAULT NULL,
  `ends_at` datetime(6) DEFAULT NULL,
  `usage_limit` int DEFAULT NULL,
  `used_count` int NOT NULL DEFAULT 0,
  `active` bit(1) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_promotion_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
INSERT INTO `promotions` (`code`,`name`,`description`,`discount_type`,`discount_value`,`min_order_amount`,`max_discount_amount`,`starts_at`,`ends_at`,`usage_limit`,`used_count`,`active`,`created_at`)
VALUES ('WELCOME10','Khuyến mãi khách mới','Giảm 10% cho đơn từ 200.000đ','PERCENT',10.00,200000.00,100000.00,NULL,NULL,NULL,0,b'1',NOW());

CREATE TABLE `notifications` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `type` varchar(30) NOT NULL,
  `title` varchar(160) NOT NULL,
  `message` varchar(1000) NOT NULL,
  `link` varchar(255) DEFAULT NULL,
  `dedup_key` varchar(150) NOT NULL,
  `is_read` bit(1) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_notification_dedup` (`dedup_key`),
  KEY `idx_notification_user` (`user_id`),
  CONSTRAINT `fk_notification_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

