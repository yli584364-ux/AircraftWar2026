package edu.hitsz.observer;

//实验六 炸弹爆炸被观察者接口
public interface BombExplodeSubject {

    //实验六 增加观察者方法
    void addObserver(BombExplodeObserver observer);

    //实验六 删除观察者方法
    void removeObserver(BombExplodeObserver observer);

    //实验六 通知全部观察者方法
    void notifyObservers();
}
