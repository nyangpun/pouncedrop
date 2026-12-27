-- 입장 토큰이 본인 것이고 아직 유효하면 1
-- KEYS: active, tokens
-- ARGV: userId, now(ms), token
local activeUntil = redis.call('ZSCORE', KEYS[1], ARGV[1])
if activeUntil and tonumber(activeUntil) > tonumber(ARGV[2]) and redis.call('HGET', KEYS[2], ARGV[1]) == ARGV[3] then
	return 1
end
return 0
