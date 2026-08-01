local holdValue = ARGV[1]
local bookedValue = ARGV[2]

for i = 1, #KEYS do
    local value = redis.call('GET', KEYS[i])
    if value and value ~= holdValue and value ~= bookedValue then
        return 0
    end
end

for i = 1, #KEYS do
    redis.call('SET', KEYS[i], 'AVAILABLE')
end

return 1
