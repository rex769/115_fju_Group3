#!/usr/bin/env node
// 全聯小時達條碼查詢
//   node server.mjs            → GET /barcode/<條碼>[?shopNo=<門市代號>]
//   node server.mjs test       → 自我檢查
// 環境變數：PORT(8790) HOST(0.0.0.0) SHOP_NO(025700)
import http from 'node:http'
import assert from 'node:assert/strict'

const API = 'https://mwebapi.pxgo.com.tw/api/'
const { PORT = 8790, HOST = '0.0.0.0', SHOP_NO = '025700' } = process.env

async function post(path, body, authorization) {
  const r = await fetch(API + path, {
    method: 'POST',
    headers: { 'content-type': 'application/json', ...(authorization && { authorization }) },
    body: JSON.stringify(body),
    signal: AbortSignal.timeout(10_000),
  })
  return r.json()
}

// 訪客 token：shop.pxgo.com.tw 前端對未登入訪客寫死的同一組帳密，效期 24h
const login = async () => {
  const { data } = await post('member/login', { username: '1', password: '123456' })
  return data.tokenHead + data.token
}

let token // Promise<string>；不看 exp，過期就靠上游回 401 重登一次
async function px(path, body) {
  for (let i = 0; i < 2; i++) {
    token ??= login().catch(e => { token = undefined; throw e })
    const j = await post(path, body, await token)
    if (j.code !== 401) return j
    token = undefined
  }
  throw new Error('上游持續回 401')
}

// 上游是模糊搜尋，會混進不相干的商品，只收條碼完全相同的那筆
function pick(goods, barcode) {
  const g = (goods || []).find(g => g.goodsBarcode === barcode)
  if (!g) return null
  const p = g.promotionInfoVO || g.promotionInfoVO2
  return {
    barcode: g.goodsBarcode,
    name: g.goodName,
    spec: g.goodsSpec,
    price: g.goodPrice,
    listPrice: g.suggestSellPrice,
    promo: p ? { qty: p.prsQty, price: p.spriceCombine, start: p.startTime, end: p.endTime } : null,
    stock: g.goodsStore,
    image: g.goodPicUrl,
    category: g.qtCategoryName1,
    raw: g,
  }
}

const send = (res, status, body) => {
  res.writeHead(status, { 'content-type': 'application/json; charset=utf-8' })
  res.end(JSON.stringify(body))
}

const server = http.createServer(async (req, res) => {
  // ponytail: 一條 regex 同時當路由和輸入驗證，要加別的參數再換 URL 解析
  const m = req.method === 'GET' && req.url.match(/^\/barcode\/(\d{8,14})(?:\?shopNo=(\d{6}))?$/)
  if (!m) return send(res, 400, { error: '用法: GET /barcode/<8-14 位數字>[?shopNo=<6 位數字>]' })
  const [, barcode, shopNo = SHOP_NO] = m
  try {
    const j = await px('goods/getSearchGoodsList', { channel: 1, goodName: barcode, shopNo, sort: 1, sortType: 2 })
    if (j.code !== 200) return send(res, 502, { error: j.message })
    const good = pick(j.data?.goods, barcode)
    send(res, good ? 200 : 404, good ? { shopNo, ...good } : { error: '查無此條碼', barcode, shopNo })
  } catch (e) {
    send(res, 502, { error: String(e.message || e) })
  }
})

if (process.argv[2] === 'test') {
  const goods = [
    { goodsBarcode: '4710036011036', goodName: 'fuzzy' },
    { goodsBarcode: '4719783003035', goodName: 'hit', promotionInfoVO2: { prsQty: 2, spriceCombine: 239 } },
  ]
  assert.equal(pick(goods, '4719783003035').name, 'hit')
  assert.equal(pick(goods, '4719783003035').promo.price, 239)
  assert.equal(pick(goods, '4710036011036').promo, null)
  assert.equal(pick(goods, '4710088412345'), null)
  assert.equal(pick(null, '4710088412345'), null)
  console.log('ok')
} else {
  server.listen(PORT, HOST, () => console.log(`http://${HOST}:${PORT}/barcode/4719783003035`))
}
