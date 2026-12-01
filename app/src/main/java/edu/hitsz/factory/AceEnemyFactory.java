package edu.hitsz.factory;

import edu.hitsz.aircraft.AbstractAircraft;
import edu.hitsz.aircraft.AceEnemy;

/**
 * 王牌敌机工厂
 * 实验二：工厂方法模式 - 创建王牌敌机
 * Modified: 3/31 - 实验二新增
 * @author hitsz
 */
public class AceEnemyFactory implements EnemyFactory {
    
    @Override
    public AbstractAircraft createEnemy(int locationX, int locationY, int speedX, int speedY, int hp) {
        return new AceEnemy(locationX, locationY, speedX, speedY, hp);
    }
}
