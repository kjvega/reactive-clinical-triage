-- KEYS: patient, active patients per level, partition marker
-- ARGV: patient version, level, "1" if the patient is active, seconds to remember a discharged patient
redis.call('SET', KEYS[3], '1')

local lastVersion = tonumber(redis.call('HGET', KEYS[1], 'version') or '0')
if tonumber(ARGV[1]) <= lastVersion then
    return 0
end

local countedLevel = redis.call('HGET', KEYS[1], 'countedLevel')
if countedLevel then
    redis.call('HINCRBY', KEYS[2], countedLevel, -1)
end

redis.call('HSET', KEYS[1], 'version', ARGV[1])
if ARGV[3] == '1' then
    redis.call('HSET', KEYS[1], 'countedLevel', ARGV[2])
    redis.call('HINCRBY', KEYS[2], ARGV[2], 1)
    redis.call('PERSIST', KEYS[1])
else
    redis.call('HDEL', KEYS[1], 'countedLevel')
    redis.call('EXPIRE', KEYS[1], ARGV[4])
end
return 1
