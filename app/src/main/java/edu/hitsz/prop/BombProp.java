package edu.hitsz.prop;

import edu.hitsz.aircraft.HeroAircraft;
import edu.hitsz.application.Playfield;
import edu.hitsz.observer.BombExplodeObserver;
import edu.hitsz.observer.BombExplodeSubject;

import java.util.ArrayList;
import java.util.List;

/**
 * 炸弹道具
 * 英雄机拾取后清除屏幕上所有敌机
 * @author hitsz
 */
public class BombProp extends AbstractProp implements BombExplodeSubject {

    //实验六 炸弹道具观察者列表
    private final List<BombExplodeObserver> observers = new ArrayList<>();

    public BombProp(int locationX, int locationY, int speedX, int speedY) {
        super(locationX, locationY, speedX, speedY);
    }

    @Override
    public void forward() {
        super.forward();
        // 判定 y 轴向下飞行出界
        if (locationY >= Playfield.HEIGHT) {
            vanish();
        }
    }

    @Override
    public void activate(HeroAircraft hero) {
        //实验六 炸弹道具通知所有观察者
        notifyObservers();
        System.out.println("BombSupply active!");
    }

    @Override
    //实验六 炸弹道具增加观察者
    public void addObserver(BombExplodeObserver observer) {
        observers.add(observer);
    }

    @Override
    //实验六 炸弹道具删除观察者
    public void removeObserver(BombExplodeObserver observer) {
        observers.remove(observer);
    }

    @Override
    //实验六 炸弹道具通知观察者
    public void notifyObservers() {
        List<BombExplodeObserver> observerSnapshot = new ArrayList<>(observers);
        for (BombExplodeObserver observer : observerSnapshot) {
            observer.update();
        }
        observers.clear();
    }
}
