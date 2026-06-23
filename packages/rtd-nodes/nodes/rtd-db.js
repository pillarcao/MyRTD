'use strict';
// rtd-db：数据库连接选择（SiView Database Configuration）。引用一个【命名连接】，
// 命名连接（含 DB2/Oracle 等的主机/凭据）集中在门户「数据库连接」页配置，存 connections.json。
module.exports = function (RED) {
  require('./_engine').registerAdmin(RED);
  function DbConfig(n) {
    RED.nodes.createNode(this, n);
    this.conn = n.conn || 'main'; // 命名连接
  }
  RED.nodes.registerType('rtd-db', DbConfig);
};
