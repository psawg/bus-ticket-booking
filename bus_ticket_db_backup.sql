CREATE DATABASE  IF NOT EXISTS `bus_ticket_db` /*!40100 DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci */ /*!80016 DEFAULT ENCRYPTION='N' */;
USE `bus_ticket_db`;
-- MySQL dump 10.13  Distrib 8.0.46, for Win64 (x86_64)
--
-- Host: localhost    Database: bus_ticket_db
-- ------------------------------------------------------
-- Server version	8.0.46

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;

--
-- Table structure for table `buses`
--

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

--
-- Dumping data for table `buses`
--

LOCK TABLES `buses` WRITE;
/*!40000 ALTER TABLE `buses` DISABLE KEYS */;
INSERT INTO `buses` VALUES (1,'Phương Trang - Giường nằm','51B-123.46',40),(2,'Phương Trang - Giường nằm','51B-123.45',40),(3,'Thành Bưởi - Limousine','51B-999.99',34),(4,'Hoàng Long - Giường nằm','29B-567.89',40),(5,'Hải Vân - Limousine VIP','43B-111.22',20),(6,'Kumho Samco - Ghế ngồi','51B-333.44',30),(7,'Văn Minh - Phòng nằm VIP','51B-686.86',24),(8,'Hoa Mai - Limousine 16 chỗ','72B-024.68',16),(9,'Tâm Hạnh - Giường nằm','51B-456.78',40),(10,'Sao Việt - Cabin Đôi Sapa','29B-888.66',22);
/*!40000 ALTER TABLE `buses` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `routes`
--

DROP TABLE IF EXISTS `routes`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `routes` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `departure` varchar(255) DEFAULT NULL,
  `destination` varchar(255) DEFAULT NULL,
  `distance_km` double DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=9 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `routes`
--

LOCK TABLES `routes` WRITE;
/*!40000 ALTER TABLE `routes` DISABLE KEYS */;
INSERT INTO `routes` VALUES (1,'TP. Hồ Chí Minh','Đà Lạt',300.5),(2,'TP. Hồ Chí Minh','Nha Trang',430),(3,'Hà Nội','Sapa',315),(4,'Đà Nẵng','Huế',100),(5,'TP. Hồ Chí Minh','Cần Thơ',170),(6,'TP. Hồ Chí Minh','Vũng Tàu',105),(7,'TP. Hồ Chí Minh','Phan Thiết',200),(8,'Đà Nẵng','Quy Nhơn',310);
/*!40000 ALTER TABLE `routes` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `tickets`
--

DROP TABLE IF EXISTS `tickets`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `tickets` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `booking_time` datetime(6) DEFAULT NULL,
  `checked_in_by` varchar(100) DEFAULT NULL,
  `passenger_name` varchar(100) NOT NULL,
  `passenger_phone` varchar(15) NOT NULL,
  `seat_number` varchar(10) NOT NULL,
  `status` varchar(25) NOT NULL,
  `ticket_code` varchar(30) NOT NULL,
  `total_price` decimal(12,2) NOT NULL,
  `trip_id` bigint NOT NULL,
  `user_id` bigint DEFAULT NULL,
  `booking_channel` varchar(20) DEFAULT NULL,
  `cancel_reason` varchar(255) DEFAULT NULL,
  `cancelled_at` datetime(6) DEFAULT NULL,
  `paid_at` datetime(6) DEFAULT NULL,
  `passenger_email` varchar(120) DEFAULT NULL,
  `payment_expires_at` datetime(6) DEFAULT NULL,
  `payment_method` varchar(20) DEFAULT NULL,
  `payment_ref` varchar(50) DEFAULT NULL,
  `payment_status` varchar(25) DEFAULT NULL,
  `refund_amount` decimal(12,2) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKcvl4jbu5fln08ltem9rrmtp8w` (`ticket_code`),
  KEY `FKbcjlnu2low7r5vfimxextqab9` (`trip_id`),
  KEY `FK4eqsebpimnjen0q46ja6fl2hl` (`user_id`),
  CONSTRAINT `FK4eqsebpimnjen0q46ja6fl2hl` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `FKbcjlnu2low7r5vfimxextqab9` FOREIGN KEY (`trip_id`) REFERENCES `trips` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=31 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `tickets`
--

LOCK TABLES `tickets` WRITE;
/*!40000 ALTER TABLE `tickets` DISABLE KEYS */;
INSERT INTO `tickets` VALUES (1,'2026-11-12 09:15:00.000000','Trần Minh Điều Hành','Nguyễn Văn Khách','0901000003','A01','CHECKED_IN','SGU-1001',250000.00,1,8,'ONLINE',NULL,NULL,'2026-11-12 09:17:00.000000','nhap_email_cua_ban@gmail.com',NULL,'QR_BANK','PAY-1001AA','PAID',NULL),(2,'2026-11-12 10:20:00.000000','Trần Minh Điều Hành','Trần Minh Anh','0918456789','A02','CHECKED_IN','SGU-1002',250000.00,1,9,'ONLINE',NULL,NULL,'2026-11-12 10:22:00.000000','minhanh.tran@gmail.com',NULL,'VNPAY','PAY-1002BB','PAID',NULL),(3,'2026-11-13 14:00:00.000000','Lê Thị Thu Hà','Hoàng Gia Huy','0939888777','B01','CHECKED_IN','SGU-1003',250000.00,1,10,'OFFLINE',NULL,NULL,'2026-11-13 14:00:00.000000','giahuy.hoang@gmail.com',NULL,'CASH','POS-1003CC','PAID',NULL),(4,'2026-11-13 16:45:00.000000',NULL,'Võ Ngọc Bích','0977555444','B02','CANCELLED','SGU-1004',250000.00,1,11,'ONLINE','Thay đổi lịch công tác (>24h)','2026-11-13 20:00:00.000000','2026-11-13 16:48:00.000000','ngocbich.vo@gmail.com',NULL,'QR_BANK','PAY-1004DD','REFUNDED',250000.00),(5,'2026-11-14 08:30:00.000000','Trần Minh Điều Hành','Trần Minh Anh','0918456789','A01','CHECKED_IN','SGU-1005',400000.00,2,9,'ONLINE',NULL,NULL,'2026-11-14 08:31:00.000000','minhanh.tran@gmail.com',NULL,'VNPAY','PAY-1005EE','PAID',NULL),(6,'2026-11-14 11:10:00.000000','Lê Thị Thu Hà','Lâm Quốc Khánh','0914222333','A02','CHECKED_IN','SGU-1006',400000.00,2,12,'ONLINE',NULL,NULL,'2026-11-14 11:13:00.000000','quockhanh.lam@gmail.com',NULL,'QR_BANK','PAY-1006FF','PAID',NULL),(7,'2026-11-16 07:00:00.000000','Vũ Đức Mạnh','Phan Thảo Vy','0933666999','A01','CHECKED_IN','SGU-1007',350000.00,3,13,'ONLINE',NULL,NULL,'2026-11-16 07:02:00.000000','thaovy.phan@gmail.com',NULL,'VNPAY','PAY-1007GG','PAID',NULL),(8,'2026-11-17 19:30:00.000000','Vũ Đức Mạnh','Ngô Lan Phương','0988111333','A02','CHECKED_IN','SGU-1008',350000.00,3,NULL,'OFFLINE',NULL,NULL,'2026-11-17 19:30:00.000000','lanphuong.ngo@gmail.com',NULL,'CASH','POS-1008HH','PAID',NULL),(9,'2026-11-19 09:00:00.000000','Nguyễn Hoàng Phúc','Bùi Đức Thịnh','0982111444','A01','CHECKED_IN','SGU-1009',150000.00,4,14,'ONLINE',NULL,NULL,'2026-11-19 09:01:00.000000','ducthinh.bui@gmail.com',NULL,'QR_BANK','PAY-1009II','PAID',NULL),(10,'2026-11-23 10:00:00.000000',NULL,'Nguyễn Văn Khách','0901000003','A01','BOOKED','SGU-2001',180000.00,5,8,'ONLINE',NULL,NULL,'2026-11-23 10:02:00.000000','nhap_email_cua_ban@gmail.com',NULL,'QR_BANK','PAY-2001AA','PAID',NULL),(11,'2026-11-23 14:20:00.000000',NULL,'Nguyễn Văn Khách','0901000003','A01','BOOKED','SGU-2002',280000.00,6,8,'ONLINE',NULL,NULL,'2026-11-23 14:22:00.000000','nhap_email_cua_ban@gmail.com',NULL,'VNPAY','PAY-2002BB','PAID',NULL),(12,'2026-11-24 09:00:00.000000',NULL,'Nguyễn Văn Khách','0901000003','A01','BOOKED','SGU-2003',290000.00,8,8,'ONLINE',NULL,NULL,'2026-11-24 09:02:00.000000','nhap_email_cua_ban@gmail.com',NULL,'QR_BANK','PAY-2003CC','PAID',NULL),(13,'2026-11-23 15:00:00.000000',NULL,'Trần Minh Anh','0918456789','A02','BOOKED','SGU-2004',280000.00,6,9,'ONLINE',NULL,NULL,'2026-11-23 15:03:00.000000','minhanh.tran@gmail.com',NULL,'QR_BANK','PAY-2004DD','PAID',NULL),(14,'2026-11-24 08:10:00.000000',NULL,'Hoàng Gia Huy','0939888777','B01','BOOKED','SGU-2005',280000.00,6,10,'OFFLINE',NULL,NULL,'2026-11-24 08:10:00.000000','giahuy.hoang@gmail.com',NULL,'CASH','POS-2005EE','PAID',NULL),(15,'2026-11-24 11:20:00.000000',NULL,'Võ Ngọc Bích','0977555444','A05','BOOKED','SGU-2006',420000.00,7,11,'ONLINE',NULL,NULL,'2026-11-24 11:22:00.000000','ngocbich.vo@gmail.com',NULL,'VNPAY','PAY-2006FF','PAID',NULL),(16,'2026-11-24 13:45:00.000000',NULL,'Lâm Quốc Khánh','0914222333','A02','BOOKED','SGU-2007',290000.00,8,12,'ONLINE',NULL,NULL,'2026-11-24 13:47:00.000000','quockhanh.lam@gmail.com',NULL,'QR_BANK','PAY-2007GG','PAID',NULL),(17,'2026-11-24 16:00:00.000000',NULL,'Phan Thảo Vy','0933666999','A01','BOOKED','SGU-2008',360000.00,9,13,'ONLINE',NULL,NULL,'2026-11-24 16:02:00.000000','thaovy.phan@gmail.com',NULL,'VNPAY','PAY-2008HH','PAID',NULL),(18,'2026-11-24 17:30:00.000000',NULL,'Đinh Mỹ Duyên','0948777111','A03','BOOKED','SGU-2009',165000.00,10,15,'OFFLINE',NULL,NULL,'2026-11-24 17:30:00.000000','myduyen.dinh@gmail.com',NULL,'CASH','POS-2009II','PAID',NULL),(19,'2026-11-24 18:10:00.000000',NULL,'Huỳnh Tấn Phát','0965333888','A01','BOOKED','SGU-2010',190000.00,11,16,'ONLINE',NULL,NULL,'2026-11-24 18:12:00.000000','tanphat.huynh@gmail.com',NULL,'QR_BANK','PAY-2010JJ','PAID',NULL),(20,'2026-11-24 19:00:00.000000',NULL,'Trịnh Quang Khải','0944222555','B02','BOOKED','SGU-2011',220000.00,12,NULL,'OFFLINE',NULL,NULL,'2026-11-24 19:00:00.000000','quangkhai@gmail.com',NULL,'QR_BANK','POS-2011KK','PAID',NULL),(21,'2026-11-24 20:15:00.000000',NULL,'Bùi Đức Thịnh','0982111444','A01','BOOKED','SGU-2012',450000.00,14,14,'ONLINE',NULL,NULL,'2026-11-24 20:18:00.000000','ducthinh.bui@gmail.com',NULL,'VNPAY','PAY-2012LL','PAID',NULL),(22,'2026-11-22 09:00:00.000000',NULL,'Hoàng Gia Huy','0939888777','B04','CANCELLED','SGU-2013',420000.00,7,10,'ONLINE','Bận đột xuất, hủy trong 4-24h (hoàn 70%)','2026-11-25 00:30:00.000000','2026-11-22 09:03:00.000000','giahuy.hoang@gmail.com',NULL,'VNPAY','PAY-2013MM','REFUND_PENDING',294000.00),(23,'2026-11-23 11:00:00.000000',NULL,'Đinh Mỹ Duyên','0948777111','A04','CANCELLED','SGU-2014',410000.00,13,15,'ONLINE','Đổi kế hoạch du lịch (>24h, hoàn 100%)','2026-11-24 21:00:00.000000','2026-11-23 11:04:00.000000','myduyen.dinh@gmail.com',NULL,'QR_BANK','PAY-2014NN','REFUND_PENDING',410000.00),(24,'2026-11-24 22:00:00.000000',NULL,'Huỳnh Tấn Phát','0965333888','B05','CANCELLED','SGU-2015',165000.00,10,16,'ONLINE','Hết thời gian giữ ghế (10 phút)','2026-11-24 22:11:00.000000',NULL,'tanphat.huynh@gmail.com','2026-11-24 22:10:00.000000','QR_BANK','PAY-2015OO','EXPIRED',0.00),(25,'2026-11-25 02:43:05.430259',NULL,'Lâm Quốc Khánh','0914222333','A13','BOOKED','SGU-DC4E15',280000.00,6,12,'ONLINE',NULL,NULL,'2026-11-25 02:44:56.381956','psg.exorcist@gmail.com','2026-11-25 02:53:05.430259','QR_BANK','PAY-6496A52A','PAID',NULL),(26,'2026-11-25 02:43:05.430259',NULL,'Lâm Quốc Khánh','0914222333','A14','BOOKED','SGU-16CA51',280000.00,6,12,'ONLINE',NULL,NULL,'2026-11-25 02:44:56.381956','psg.exorcist@gmail.com','2026-11-25 02:53:05.430259','QR_BANK','PAY-6496A52A','PAID',NULL),(27,'2026-11-25 03:06:41.229194',NULL,'Lâm Quốc Khánh','0914222333','B11','BOOKED','SGU-42D8FC',350000.00,3,12,'ONLINE',NULL,NULL,'2026-11-25 03:07:40.071215','psg.exorcist@gmail.com','2026-11-25 03:16:41.229194','VNPAY','PAY-C2B0FA42','PAID',NULL),(28,'2026-11-25 03:08:20.502326',NULL,'Lâm Quốc Khánh','0914222333','B11','CANCELLED','SGU-D5B67C',250000.00,1,12,'ONLINE','Hết thời gian giữ ghế (10 phút)','2026-11-25 03:18:47.308735',NULL,'psg.exorcist@gmail.com','2026-11-25 03:18:20.502326','QR_BANK','PAY-CB6186EB','EXPIRED',NULL),(29,'2026-11-25 03:10:59.768101',NULL,'Lâm Quốc Khánh','0914222333','B10','CANCELLED','SGU-5F60D8',400000.00,2,12,'ONLINE','Hết thời gian giữ ghế (10 phút)','2026-11-25 03:21:20.339898',NULL,'psg.exorcist@gmail.com','2026-11-25 03:20:59.768101','QR_BANK','PAY-6C44D0B6','EXPIRED',NULL),(30,'2026-11-25 12:41:44.063801',NULL,'Lâm Quốc Khánh','0914222333','B18','BOOKED','SGU-8F8B34',280000.00,6,12,'ONLINE',NULL,NULL,'2026-11-25 12:42:01.718103','psg.exorcist@gmail.com','2026-11-25 12:51:44.063801','VNPAY','PAY-FBEDE4D7','PAID',NULL);
/*!40000 ALTER TABLE `tickets` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `trips`
--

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
) ENGINE=InnoDB AUTO_INCREMENT=17 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `trips`
--

LOCK TABLES `trips` WRITE;
/*!40000 ALTER TABLE `trips` DISABLE KEYS */;
INSERT INTO `trips` VALUES (1,'2026-11-15 16:00:00.000000','2026-11-15 08:00:00.000000',250000.00,2,1),(2,'2026-11-17 07:00:00.000000','2026-11-16 22:00:00.000000',400000.00,3,2),(3,'2026-11-18 13:30:00.000000','2026-11-18 07:30:00.000000',350000.00,4,3),(4,'2026-11-20 16:30:00.000000','2026-11-20 14:00:00.000000',150000.00,5,4),(5,'2026-11-25 08:00:00.000000','2026-11-25 05:30:00.000000',180000.00,8,6),(6,'2026-11-26 05:30:00.000000','2026-11-25 21:30:00.000000',280000.00,1,1),(7,'2026-11-26 07:00:00.000000','2026-11-25 22:00:00.000000',420000.00,3,2),(8,'2026-11-27 15:30:00.000000','2026-11-27 08:00:00.000000',290000.00,2,1),(9,'2026-11-28 06:00:00.000000','2026-11-27 22:30:00.000000',360000.00,7,1),(10,'2026-11-28 10:30:00.000000','2026-11-28 07:00:00.000000',165000.00,6,5),(11,'2026-11-28 11:30:00.000000','2026-11-28 09:00:00.000000',190000.00,8,6),(12,'2026-11-29 12:30:00.000000','2026-11-29 08:30:00.000000',220000.00,9,7),(13,'2026-12-01 06:00:00.000000','2026-11-30 21:00:00.000000',410000.00,3,2),(14,'2026-12-01 13:00:00.000000','2026-12-01 07:00:00.000000',450000.00,10,3),(15,'2026-12-02 16:00:00.000000','2026-12-02 13:30:00.000000',160000.00,5,4),(16,'2026-12-03 14:00:00.000000','2026-12-03 08:00:00.000000',260000.00,9,8);
/*!40000 ALTER TABLE `trips` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `users`
--

DROP TABLE IF EXISTS `users`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `users` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `email` varchar(100) DEFAULT NULL,
  `full_name` varchar(100) NOT NULL,
  `password` varchar(255) NOT NULL,
  `phone` varchar(15) DEFAULT NULL,
  `role` varchar(20) NOT NULL,
  `username` varchar(50) NOT NULL,
  `address` varchar(255) DEFAULT NULL,
  `cccd` varchar(20) DEFAULT NULL,
  `date_of_birth` date DEFAULT NULL,
  `department` varchar(100) DEFAULT NULL,
  `employee_code` varchar(30) DEFAULT NULL,
  `gender` varchar(10) DEFAULT NULL,
  `status` varchar(20) DEFAULT NULL,
  `working_station` varchar(150) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKr43af9ap4edm43mmtq01oddj6` (`username`)
) ENGINE=InnoDB AUTO_INCREMENT=17 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `users`
--

LOCK TABLES `users` WRITE;
/*!40000 ALTER TABLE `users` DISABLE KEYS */;
INSERT INTO `users` VALUES (1,'admin@sgu.edu.vn','Quản Trị Viên SGU','8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92','0901000001','ADMIN','admin','273 An Dương Vương, Quận 5, TP.HCM','079090000001','1990-01-01','Ban Quản Trị','QL-001','Nam','ACTIVE','Trụ sở chính SGU'),(2,'staff1@sgu.edu.vn','Trần Minh Điều Hành','8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92','0901000002','EMPLOYEE','nhanvien','Quận Bình Thạnh, TP.HCM','079096001234','1996-05-15','Điều hành & Soát vé','NV-001','Nam','ACTIVE','Bến xe Miền Đông Mới'),(3,'ha.lt@sgu.edu.vn','Lê Thị Thu Hà','8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92','0902111222','EMPLOYEE','nhanvien2','Quận 10, TP.HCM','079198004567','1998-03-12','Bán vé tại quầy POS','NV-002','Nữ','ACTIVE','Bến xe Miền Tây'),(4,'bao.pq@sgu.edu.vn','Phạm Quốc Bảo','8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92','0903222333','EMPLOYEE','nhanvien3','TP. Đà Lạt, Lâm Đồng','068095007890','1995-11-04','Điều hành bến','NV-003','Nam','LOCKED','Văn phòng Đà Lạt'),(5,'phuc.nh@sgu.edu.vn','Nguyễn Hoàng Phúc','8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92','0904333444','EMPLOYEE','nhanvien4','Quận Hải Châu, Đà Nẵng','048097002211','1997-07-19','Soát vé cổng','NV-004','Nam','ACTIVE','Bến xe Trung Tâm Đà Nẵng'),(6,'tram.dn@sgu.edu.vn','Đỗ Ngọc Trâm','8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92','0905444555','EMPLOYEE','nhanvien5','Quận Ninh Kiều, Cần Thơ','092199006655','1999-02-28','CSKH & Hoàn vé','NV-005','Nữ','ACTIVE','Bến xe Cần Thơ'),(7,'manh.vd@sgu.edu.vn','Vũ Đức Mạnh','8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92','0906555666','EMPLOYEE','nhanvien6','Quận Hoàng Mai, Hà Nội','001094008899','1994-10-10','Điều hành & Soát vé','NV-006','Nam','ACTIVE','Bến xe Giáp Bát'),(8,'nhap_email_cua_ban@gmail.com','Nguyễn Văn Khách','8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92','0901000003','CUSTOMER','khachhang','Quận 5, TP. Hồ Chí Minh',NULL,'2002-08-20',NULL,NULL,'Nam','ACTIVE',NULL),(9,'minhanh.tran@gmail.com','Trần Minh Anh','8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92','0918456789','CUSTOMER','khachhang2','Quận 3, TP. Hồ Chí Minh',NULL,'2001-09-14',NULL,NULL,'Nữ','ACTIVE',NULL),(10,'giahuy.hoang@gmail.com','Hoàng Gia Huy','8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92','0939888777','CUSTOMER','khachhang3','TP. Thủ Đức, TP.HCM',NULL,'1999-12-25',NULL,NULL,'Nam','ACTIVE',NULL),(11,'ngocbich.vo@gmail.com','Võ Ngọc Bích','8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92','0977555444','CUSTOMER','khachhang4','Quận Tân Bình, TP.HCM',NULL,'2003-04-02',NULL,NULL,'Nữ','ACTIVE',NULL),(12,'psg.exorcist@gmail.com','Lâm Quốc Khánh','8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92','0914222333','CUSTOMER','khachhang5','Quận 7, TP. Hồ Chí Minh',NULL,'2000-06-11',NULL,NULL,'Nam','ACTIVE',NULL),(13,'thaovy.phan@gmail.com','Phan Thảo Vy','8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92','0933666999','CUSTOMER','khachhang6','TP. Biên Hòa, Đồng Nai',NULL,'2002-11-30',NULL,NULL,'Nữ','ACTIVE',NULL),(14,'ducthinh.bui@gmail.com','Bùi Đức Thịnh','8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92','0982111444','CUSTOMER','khachhang7','TP. Nha Trang, Khánh Hòa',NULL,'1997-01-18',NULL,NULL,'Nam','ACTIVE',NULL),(15,'myduyen.dinh@gmail.com','Đinh Mỹ Duyên','8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92','0948777111','CUSTOMER','khachhang8','TP. Cần Thơ',NULL,'2001-05-05',NULL,NULL,'Nữ','ACTIVE',NULL),(16,'tanphat.huynh@gmail.com','Huỳnh Tấn Phát','8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92','0965333888','CUSTOMER','khachhang9','Quận Gò Vấp, TP.HCM',NULL,'1998-08-08',NULL,NULL,'Nam','ACTIVE',NULL);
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

-- Dump completed on 2026-11-25 14:07:17
