package com.feng.suixinji.ui.editor

data class StickerAsset(
    val id: String,
    val contentDescription: String
)

data class StickerCategory(
    val id: String,
    val label: String,
    val assets: List<StickerAsset>
)

object StickerCatalog {
    val categories = listOf(
        StickerCategory(
            id = "pixel",
            label = "像素画",
            assets = listOf(
                StickerAsset("pixel_heart", "像素爱心"),
                StickerAsset("pixel_star", "像素星星"),
                StickerAsset("pixel_sword", "像素宝剑"),
                StickerAsset("pixel_potion", "像素药水"),
                StickerAsset("pixel_chest", "像素宝箱"),
                StickerAsset("pixel_cloud", "像素云朵"),
                StickerAsset("pixel_moon", "像素月亮"),
                StickerAsset("pixel_gamepad", "像素手柄"),
                StickerAsset("pixel_castle", "像素城堡"),
                StickerAsset("pixel_robot", "像素机器人")
            )
        ),
        StickerCategory(
            id = "sports_equipment",
            label = "体育用品",
            assets = listOf(
                StickerAsset("sports_basketball", "篮球"),
                StickerAsset("sports_soccer_ball", "足球"),
                StickerAsset("sports_tennis_racket", "网球拍"),
                StickerAsset("sports_baseball_glove", "棒球手套"),
                StickerAsset("sports_badminton_racket", "羽毛球拍"),
                StickerAsset("sports_pingpong_paddle", "乒乓球拍"),
                StickerAsset("sports_boxing_gloves", "拳击手套"),
                StickerAsset("sports_skateboard", "滑板"),
                StickerAsset("sports_dumbbell", "哑铃"),
                StickerAsset("sports_swim_goggles", "泳镜")
            )
        ),
        StickerCategory(
            id = "sports_action",
            label = "运动动作",
            assets = listOf(
                StickerAsset("action_running", "跑步"),
                StickerAsset("action_swimming", "游泳"),
                StickerAsset("action_cycling", "骑行"),
                StickerAsset("action_basketball_shot", "投篮"),
                StickerAsset("action_soccer_kick", "踢球"),
                StickerAsset("action_tennis_swing", "挥拍"),
                StickerAsset("action_skateboarding", "滑板动作"),
                StickerAsset("action_skiing", "滑雪"),
                StickerAsset("action_yoga", "瑜伽"),
                StickerAsset("action_boxing", "拳击"),
            )
        ),
        StickerCategory(
            id = "instrument",
            label = "乐器",
            assets = listOf(
                StickerAsset("instrument_grand_piano", "三角钢琴"),
                StickerAsset("instrument_acoustic_guitar", "木吉他"),
                StickerAsset("instrument_violin", "小提琴"),
                StickerAsset("instrument_drum_kit", "架子鼓"),
                StickerAsset("instrument_trumpet", "小号"),
                StickerAsset("instrument_saxophone", "萨克斯"),
                StickerAsset("instrument_flute", "长笛"),
                StickerAsset("instrument_cello", "大提琴"),
                StickerAsset("instrument_harp", "竖琴"),
                StickerAsset("instrument_accordion", "手风琴")
            )
        ),
        StickerCategory(
            id = "food",
            label = "食品",
            assets = listOf(
                StickerAsset("food_burger", "汉堡"),
                StickerAsset("food_pizza", "披萨"),
                StickerAsset("food_sushi", "寿司"),
                StickerAsset("food_ramen", "拉面"),
                StickerAsset("food_croissant", "可颂"),
                StickerAsset("food_cake", "蛋糕"),
                StickerAsset("food_ice_cream", "冰淇淋"),
                StickerAsset("food_dumplings", "饺子"),
                StickerAsset("food_taco", "塔可"),
                StickerAsset("food_fruit_bowl", "水果碗")
            )
        ),
        StickerCategory(
            id = "weather",
            label = "天气",
            assets = listOf(
                StickerAsset("weather_sunny", "晴天"),
                StickerAsset("weather_partly_cloudy", "多云"),
                StickerAsset("weather_rain", "雨天"),
                StickerAsset("weather_thunderstorm", "雷暴"),
                StickerAsset("weather_snow", "下雪"),
                StickerAsset("weather_windy", "大风"),
                StickerAsset("weather_fog", "雾")
            )
        ),
        StickerCategory(
            id = "transport",
            label = "出行方式",
            assets = listOf(
                StickerAsset("transport_car", "汽车"),
                StickerAsset("transport_bus", "公交车"),
                StickerAsset("transport_high_speed_train", "高铁"),
                StickerAsset("transport_airplane", "飞机"),
                StickerAsset("transport_ship", "轮船")
            )
        ),
        StickerCategory(
            id = "landmark_china",
            label = "中国地标",
            assets = listOf(
                StickerAsset("landmark_china_great_wall", "长城"),
                StickerAsset("landmark_china_forbidden_city", "故宫"),
                StickerAsset("landmark_china_temple_of_heaven", "天坛"),
                StickerAsset("landmark_china_potala_palace", "布达拉宫"),
                StickerAsset("landmark_china_oriental_pearl", "东方明珠")
            )
        ),
        StickerCategory(
            id = "landmark_japan",
            label = "日本地标",
            assets = listOf(
                StickerAsset("landmark_japan_mount_fuji", "富士山"),
                StickerAsset("landmark_japan_tokyo_tower", "东京塔"),
                StickerAsset("landmark_japan_fushimi_inari", "伏见稻荷大社"),
                StickerAsset("landmark_japan_osaka_castle", "大阪城"),
                StickerAsset("landmark_japan_kiyomizu_temple", "清水寺")
            )
        ),
        StickerCategory(
            id = "landmark_europe",
            label = "欧洲地标",
            assets = listOf(
                StickerAsset("landmark_europe_eiffel_tower", "埃菲尔铁塔"),
                StickerAsset("landmark_europe_colosseum", "罗马斗兽场"),
                StickerAsset("landmark_europe_big_ben", "大本钟"),
                StickerAsset("landmark_europe_sagrada_familia", "圣家堂"),
                StickerAsset("landmark_europe_pisa_tower", "比萨斜塔")
            )
        ),
        StickerCategory(
            id = "landmark_usa",
            label = "美国地标",
            assets = listOf(
                StickerAsset("landmark_usa_statue_of_liberty", "自由女神像"),
                StickerAsset("landmark_usa_golden_gate", "金门大桥"),
                StickerAsset("landmark_usa_white_house", "白宫"),
                StickerAsset("landmark_usa_empire_state", "帝国大厦"),
                StickerAsset("landmark_usa_mount_rushmore", "总统山")
            )
        ),
        StickerCategory(
            id = "drink",
            label = "饮品",
            assets = listOf(
                StickerAsset("drink_coffee", "咖啡"),
                StickerAsset("drink_bubble_tea", "珍珠奶茶"),
                StickerAsset("drink_green_tea", "绿茶"),
                StickerAsset("drink_orange_juice", "橙汁"),
                StickerAsset("drink_lemonade", "柠檬水"),
                StickerAsset("drink_milkshake", "奶昔"),
                StickerAsset("drink_hot_chocolate", "热巧克力"),
                StickerAsset("drink_soda", "汽水"),
                StickerAsset("drink_coconut_water", "椰子水"),
                StickerAsset("drink_smoothie", "果昔")
            )
        ),
        StickerCategory(
            id = "animal",
            label = "动物",
            assets = listOf(
                StickerAsset("animal_cat_wave", "挥手小猫"),
                StickerAsset("animal_dog_happy", "开心小狗"),
                StickerAsset("animal_rabbit_reading", "读书兔子"),
                StickerAsset("animal_panda_sleepy", "困倦熊猫"),
                StickerAsset("animal_fox_curious", "好奇狐狸"),
                StickerAsset("animal_bear_hug", "拥抱小熊"),
                StickerAsset("animal_penguin_wave", "挥手企鹅"),
                StickerAsset("animal_koala_cup", "考拉喝水"),
                StickerAsset("animal_frog_jump", "跳跃青蛙"),
                StickerAsset("animal_owl_think", "思考猫头鹰")
            )
        ),
        StickerCategory(
            id = "fruit",
            label = "水果",
            assets = listOf(
                StickerAsset("fruit_apple", "苹果"),
                StickerAsset("fruit_banana", "香蕉"),
                StickerAsset("fruit_orange", "橙子"),
                StickerAsset("fruit_watermelon", "西瓜"),
                StickerAsset("fruit_pineapple", "菠萝"),
                StickerAsset("fruit_mango", "芒果"),
                StickerAsset("fruit_cherries", "樱桃")
            )
        ),
        StickerCategory(
            id = "vegetable",
            label = "蔬菜",
            assets = listOf(
                StickerAsset("vegetable_carrot", "胡萝卜"),
                StickerAsset("vegetable_broccoli", "西兰花"),
                StickerAsset("vegetable_tomato", "番茄"),
                StickerAsset("vegetable_eggplant", "茄子"),
                StickerAsset("vegetable_bell_pepper", "彩椒"),
                StickerAsset("vegetable_corn", "玉米"),
                StickerAsset("vegetable_pumpkin", "南瓜"),
                StickerAsset("vegetable_cucumber", "黄瓜"),
                StickerAsset("vegetable_onion", "洋葱"),
                StickerAsset("vegetable_cabbage", "卷心菜")
            )
        )
    )
}
