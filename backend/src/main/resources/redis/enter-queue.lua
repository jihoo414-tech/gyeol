-- 줄 서기와 순서 확인을 한 번에 처리합니다. 스크립트는 다른 명령과 겹치지 않으므로 정원을 넘겨 들여보내지 않습니다.
-- KEYS: 1 기다리는 회원, 2 입장한 회원, 3 마지막으로 확인한 시각, 4 다음 순번, 5 대기표
-- ARGV: 1 회원 번호(순서만 확인하면 빈 값), 2 정원, 3 입장 뒤 쓸 수 있는 시간(ms), 4 줄에서 빼는 시간(ms)
-- 결과: {0, 앞에 있는 회원 수} 대기, {1, 입장이 끝나는 시각(ms)} 입장, {2, 0} 줄에 없음
local time = redis.call('TIME')
local now = time[1] * 1000 + math.floor(time[2] / 1000)
local capacity, passMs, goneMs = tonumber(ARGV[2]), tonumber(ARGV[3]), tonumber(ARGV[4])
local keepMs = math.max(passMs, goneMs) + 60000

local member = ARGV[1]
local joining = member ~= ''
if not joining then
  member = redis.call('GET', KEYS[5])
  if not member then return {2, 0} end
end

redis.call('ZREMRANGEBYSCORE', KEYS[2], '-inf', now)
local gone = redis.call('ZRANGEBYSCORE', KEYS[3], '-inf', now - goneMs, 'LIMIT', 0, 500)
if #gone > 0 then
  redis.call('ZREM', KEYS[1], unpack(gone))
  redis.call('ZREM', KEYS[3], unpack(gone))
end

local expiresAt = redis.call('ZSCORE', KEYS[2], member)
local waiting = redis.call('ZSCORE', KEYS[1], member)
if not expiresAt and not waiting then
  if not joining then return {2, 0} end
  redis.call('ZADD', KEYS[1], redis.call('INCR', KEYS[4]), member)
end
redis.call('SET', KEYS[5], member, 'PX', keepMs)

local result
if expiresAt then
  result = {1, tonumber(expiresAt)}
else
  local ahead = redis.call('ZRANK', KEYS[1], member)
  if ahead < capacity - redis.call('ZCARD', KEYS[2]) then
    redis.call('ZREM', KEYS[1], member)
    redis.call('ZREM', KEYS[3], member)
    redis.call('ZADD', KEYS[2], now + passMs, member)
    result = {1, now + passMs}
  else
    redis.call('ZADD', KEYS[3], now, member)
    result = {0, ahead}
  end
end
-- 발매가 끝나 아무도 오지 않으면 저절로 지워집니다.
for i = 1, 4 do redis.call('PEXPIRE', KEYS[i], keepMs) end
return result
