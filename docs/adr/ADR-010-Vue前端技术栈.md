# ADR-010 Vue前端技术栈

**背景**　患者使用 Web 或微信小程序，其他角色通过 Web 工作台处理业务。

**决策**　Web 使用 Vue 3、Vite、Vue Router、Pinia 和 Ant Design Vue 4。患者端使用 uni-app、Vue 3 和 Pinia。

**影响**　共用接口及角色定义。Web 使用浏览器会话存储，小程序单独处理本地令牌、页面栈和文件传输。
