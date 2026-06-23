// Node-RED 运行时配置（MyRTD）。
// 自定义 RTD 节点从 workspace 包 packages/rtd-nodes 加载（nodesDir）。
const path = require('node:path');

module.exports = {
  flowFile: 'flows.json',
  flowFilePretty: true,
  userDir: __dirname,

  // 从 monorepo 的 rtd-nodes 包加载自定义节点
  nodesDir: [path.resolve(__dirname, '..', '..', 'packages', 'rtd-nodes')],

  uiPort: process.env.NODE_RED_PORT || 1880,

  // 编辑器
  editorTheme: {
    page: { title: 'MyRTD · 规则编辑器' },
    header: { title: 'MyRTD RTD 规则编辑器' },
    palette: { categories: ['RTD', 'subflows', 'common', 'function', 'network', 'sequence', 'parser', 'storage'] }
  },

  // 让节点可读到数据库路径等
  functionGlobalContext: {
    rtdDbPath: path.resolve(__dirname, '..', '..', 'data', 'rtd.sqlite')
  },

  logging: {
    console: { level: 'info', metrics: false, audit: false }
  }
};
