-- 만료된 입장과 떠난 대기자를 치우고, 빈자리만큼 앞에서부터 입장시킨다. 입장시킨 인원을 돌려준다.
-- KEYS: waiting, active, seen, tokens
-- ARGV: now(ms), 입장 만료 시각(ms), 최대 입장 인원, 이 시각 이후 접속이 없으면 이탈(ms), 토큰 시드
for _, user in ipairs(redis.call('ZRANGEBYSCORE', KEYS[2], '-inf', ARGV[1])) do
	redis.call('ZREM', KEYS[2], user)
	redis.call('HDEL', KEYS[4], user)
end
for _, user in ipairs(redis.call('ZRANGEBYSCORE', KEYS[3], '-inf', ARGV[4])) do
	redis.call('ZREM', KEYS[1], user)
	redis.call('ZREM', KEYS[3], user)
end

local slots = tonumber(ARGV[3]) - redis.call('ZCARD', KEYS[2])
if slots <= 0 then
	return 0
end
local popped = redis.call('ZPOPMIN', KEYS[1], slots)
for i = 1, #popped, 2 do
	local user = popped[i]
	redis.call('ZREM', KEYS[3], user)
	redis.call('ZADD', KEYS[2], ARGV[2], user)
	redis.call('HSET', KEYS[4], user, redis.sha1hex(ARGV[5] .. ':' .. user))
end
return #popped / 2
