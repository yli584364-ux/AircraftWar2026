package edu.hitsz.factory;

import edu.hitsz.prop.*;

/**
 * 道具简单工厂
 * 实验二：简单工厂模式 - 根据类型创建不同的道具对象
 * Modified: 3/31 - 实验二新增
 * @author hitsz
 */
public class PropFactory {

    // 道具类型常量
    public static final int BLOOD_PROP = 1;      // 加血道具
    public static final int BULLET_PROP = 2;     // 火力道具
    public static final int BULLET_PLUS_PROP = 3;// 超级火力道具
    public static final int BOMB_PROP = 4;       // 炸弹道具
    public static final int FREEZE_PROP = 5;     // 冰冻道具

    /**
     * 根据类型创建道具
     * @param type 道具类型
     * @param x 道具初始x坐标
     * @param y 道具初始y坐标
     * @param speedX x轴速度
     * @param speedY y轴速度
     * @return 对应类型的道具对象
     */
    public static AbstractProp createProp(int type, int x, int y, int speedX, int speedY) {
        switch (type) {
            case BLOOD_PROP:
                return new BloodProp(x, y, speedX, speedY);
            case BULLET_PROP:
                return new BulletProp(x, y, speedX, speedY);
            case BULLET_PLUS_PROP:
                return new BulletPlusProp(x, y, speedX, speedY);
            case BOMB_PROP:
                return new BombProp(x, y, speedX, speedY);
            case FREEZE_PROP:
                return new FreezeProp(x, y, speedX, speedY);
            default:
                throw new IllegalArgumentException("Unknown prop type: " + type);
        }
    }

    /**
     * 随机创建道具（不含冰冻，用于精锐敌机掉落）
     */
    public static AbstractProp createRandomPropWithoutFreeze(int x, int y, int speedX, int speedY) {
        int type = (int) (Math.random() * 4) + 1; // 1-4，不含冰冻
        return createProp(type, x, y, speedX, speedY);
    }

    /**
     * 随机创建道具（含全部5种，用于王牌敌机掉落）
     */
    public static AbstractProp createRandomProp(int x, int y, int speedX, int speedY) {
        int type = (int) (Math.random() * 5) + 1; // 1-5，含全部道具
        return createProp(type, x, y, speedX, speedY);
    }
}
