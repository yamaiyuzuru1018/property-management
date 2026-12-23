# 小区物业管理系统

简易小区物业管理系统，包含业主和住房档案、物业收费、报修工单、投诉建议、访客预约、车位分配及社区家事公告。页面采用 Vue 3，后端为 Spring Boot 3 + JDBC，默认使用本地 H2 数据库，也可改用 MySQL。

## 运行

环境：JDK 17+、Maven 3.8+。在项目目录执行：

```bash
mvn spring-boot:run
```

浏览器访问 `http://localhost:8107`。H2 控制台地址为 `http://localhost:8107/h2-console`，JDBC URL 为 `jdbc:h2:file:./data/property_management`，用户名 `sa`，密码留空。

## 主要操作

先录入业主和住房，再在住房列表中关联业主。物业收费和报修记录必须关联相同的业主住房。收费可登记缴费；报修按待受理、维修中、已完成推进；投诉建议可回复；访客登记后审核，通过后可登记离开；车位可分配给业主或释放。社区家事模块用于维护活动和公告。

## 数据库

应用启动时自动执行 `src/main/resources/schema.sql`。默认 H2 文件保存在 `data` 目录。改用 MySQL 时，修改 `application.properties` 中的数据源连接、用户名和密码，并在 MySQL 中先创建数据库。

## 文档

详细说明见 `设计文档.md`；日常操作见 `操作说明.md`。
