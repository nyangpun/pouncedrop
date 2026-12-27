-- 대기열에 들어가거나(join=1) 내 순번을 확인한다. 확인할 때마다 마지막 접속 시각을 갱신한다.
-- KEYS: waiting, active, seen, tokens, seq
-- ARGV: userId, now(ms), join
local activeUntil = redis.call('ZSCORE', KEYS[2], ARGV[1])
if activeUntil and tonumber(activeUntil) > tonumber(ARGV[2]) then
	return {'ENTERED', redis.call('HGET', KEYS[4], ARGV[1]), activeUntil}
end

local rank = redis.call('ZRANK', KEYS[1], ARGV[1])
if not rank then
	if ARGV[3] ~= '1' then
		return {'NONE'}
	end
	-- 시각 대신 증가하는 번호를 점수로 써서 같은 밀리초에 들어와도 순서가 정해진다
	redis.call('ZADD', KEYS[1], redis.call('INCR', KEYS[5]), ARGV[1])
	rank = redis.call('ZRANK', KEYS[1], ARGV[1])
end
redis.call('ZADD', KEYS[3], ARGV[2], ARGV[1])
return {'WAITING', tostring(rank + 1), tostring(redis.call('ZCARD', KEYS[1]))}
