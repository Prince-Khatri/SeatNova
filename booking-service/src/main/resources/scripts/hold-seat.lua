local holdValue = ARGV[1]
local ttlMillis = ARGV[2]

for i = 1, #KEYS do
    local value = redis.call('GET', KEYS[i])

    if value and value ~= 'AVAILABLE' and value ~= holdValue then
        return 0
    end
end

for i = 1, #KEYS do
    redis.call('SET', KEYS[i], holdValue, 'PX', ttlMillis)
end

return 1
