-- MySQL dump 10.13  Distrib 5.7.26, for Win64 (x86_64)
--
-- Host: 127.0.0.1    Database: daily_report_management
-- ------------------------------------------------------
-- Server version	5.7.26

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!40101 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;

--
-- Table structure for table `sales_business_report`
--

DROP TABLE IF EXISTS `sales_business_report`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!40101 SET character_set_client = utf8 */;
CREATE TABLE `sales_business_report` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `user_id` bigint(20) NOT NULL,
  `report_date` date NOT NULL,
  `unfinished_customers` json NOT NULL COMMENT '截至当日累计未完成客户列表',
  `total_amount` decimal(14,2) NOT NULL DEFAULT '0.00',
  `total_contribution` decimal(14,2) NOT NULL DEFAULT '0.00',
  `submitted_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sales_business_user_date` (`user_id`,`report_date`),
  KEY `idx_sales_business_date_amount` (`report_date`,`total_amount`),
  CONSTRAINT `fk_sales_business_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=18 DEFAULT CHARSET=utf8mb4 COMMENT='业务员日报第三部分：累计未完成业务情况';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `sales_business_report`
--

LOCK TABLES `sales_business_report` WRITE;
/*!40000 ALTER TABLE `sales_business_report` DISABLE KEYS */;
INSERT INTO `sales_business_report` VALUES (1,1,'2026-08-01','[]',12000.00,6960.00,'2026-08-04 17:26:45','2026-08-04 17:26:45','2026-08-04 17:26:45'),(2,2,'2026-08-01','[]',15200.00,8816.00,'2026-08-04 17:26:45','2026-08-04 17:26:45','2026-08-04 17:26:45'),(3,3,'2026-08-01','[]',18400.00,10672.00,'2026-08-04 17:26:45','2026-08-04 17:26:45','2026-08-04 17:26:45'),(4,4,'2026-08-01','[]',21600.00,12528.00,'2026-08-04 17:26:45','2026-08-04 17:26:45','2026-08-04 17:26:45'),(5,5,'2026-08-01','[]',24800.00,14384.00,'2026-08-04 17:26:45','2026-08-04 17:26:45','2026-08-04 17:26:45'),(6,1,'2026-08-02','[]',13800.00,8004.00,'2026-08-04 17:26:45','2026-08-04 17:26:45','2026-08-04 17:26:45'),(7,2,'2026-08-02','[]',17000.00,9860.00,'2026-08-04 17:26:45','2026-08-04 17:26:45','2026-08-04 17:26:45'),(8,3,'2026-08-02','[]',20200.00,11716.00,'2026-08-04 17:26:45','2026-08-04 17:26:45','2026-08-04 17:26:45'),(9,4,'2026-08-02','[]',23400.00,13572.00,'2026-08-04 17:26:45','2026-08-04 17:26:45','2026-08-04 17:26:45'),(10,5,'2026-08-02','[]',26600.00,15428.00,'2026-08-04 17:26:45','2026-08-04 17:26:45','2026-08-04 17:26:45'),(11,1,'2026-08-03','[]',15600.00,9048.00,'2026-08-04 17:26:45','2026-08-04 17:26:45','2026-08-04 17:26:45'),(12,2,'2026-08-03','[]',18800.00,10904.00,'2026-08-04 17:26:45','2026-08-04 17:26:45','2026-08-04 17:26:45'),(13,3,'2026-08-03','[]',22000.00,12760.00,'2026-08-04 17:26:46','2026-08-04 17:26:46','2026-08-04 17:26:46'),(14,4,'2026-08-03','[]',25200.00,14616.00,'2026-08-04 17:26:46','2026-08-04 17:26:46','2026-08-04 17:26:46'),(15,5,'2026-08-03','[]',28400.00,16472.00,'2026-08-04 17:26:46','2026-08-04 17:26:46','2026-08-04 17:26:46'),(16,1,'2026-08-04','[{\"amount\": 18000, \"unitPrice\": \"6000元/件\", \"businessType\": \"三件发明专利\", \"customerName\": \"怡启（上海）文化传媒有限公司\", \"contributionAmount\": 11700, \"expectedCompletionDate\": \"预计8.10\"}, {\"amount\": 5000, \"unitPrice\": \"前期5000，后期10000\", \"businessType\": \"高企\", \"customerName\": \"珍时信息技术（上海）有限公司\", \"contributionAmount\": 3000, \"expectedCompletionDate\": \"预计8.10\"}]',23000.00,14700.00,'2026-08-04 17:41:05','2026-08-04 17:32:35','2026-08-04 17:41:05'),(17,1,'2026-08-05','[{\"amount\": 1000, \"unitPrice\": \"6000\", \"businessType\": \"A\", \"customerName\": \"A\", \"contributionAmount\": 100, \"expectedCompletionDate\": \"8.10\"}]',1000.00,100.00,'2026-08-05 09:46:41','2026-08-05 09:46:41','2026-08-05 09:46:41');
/*!40000 ALTER TABLE `sales_business_report` ENABLE KEYS */;
UNLOCK TABLES;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-08-05 10:28:33
