-- KEYS: 1 입장한 회원, ARGV: 1 회원 번호. 서버마다 시계가 달라도 되도록 Redis의 시각과 비교합니다.
local expiresAt = redis.call('ZSCORE', KEYS[1], ARGV[1])
local time = redis.call('TIME')
return expiresAt and tonumber(expiresAt) > time[1] * 1000 + math.floor(time[2] / 1000)
