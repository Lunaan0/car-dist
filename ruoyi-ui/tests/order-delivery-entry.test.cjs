const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const page = fs.readFileSync(path.resolve(__dirname, '../src/views/dist/order/index.vue'), 'utf8')

assert.match(page, /deliveryBlockingReason\(\)/)
assert.match(page, /订单尾款尚未支付，暂不能登记交车资料/)
assert.match(page, /if \(this\.canRegisterDelivery\) \{\s*this\.handleDelivery\(this\.detail\)/)
assert.match(page, /handleDelivery\(row\) \{\s*if \(!this\.canRegisterDelivery\)/)
assert.match(page, /submitDelivery\(\) \{\s*if \(!this\.canRegisterDelivery\)/)
assert.doesNotMatch(page, /this\.\$nextTick\(\(\) => this\.handleDelivery\(this\.detail\)\)/)

console.log('order delivery entry contract passed')
