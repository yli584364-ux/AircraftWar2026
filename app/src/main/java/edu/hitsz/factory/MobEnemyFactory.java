package edu.hitsz.factory;

import edu.hitsz.aircraft.AbstractAircraft;
import edu.hitsz.aircraft.MobEnemy;

/**
 * 普通敌机工厂
 * 实验二：工厂方法模式 - 创建普通敌机
 * Modified: 3/31 - 实验二新增
 * @author hitsz
 */
public class MobEnemyFactory implements EnemyFactory {
    
    @Override
    public AbstractAircraft createEnemy(int locationX, int locationY, int speedX, int speedY, int hp) {
        return new MobEnemy(locationX, locationY, speedX, speedY, hp);
    }
}
