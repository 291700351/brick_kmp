// 约定插件的宿主工程：把"每个库模块都要写一遍"的构建逻辑收在这里。
// 新增模块只要 plugins { id("brick.publishing") } 一行。
plugins {
    `kotlin-dsl`
}

group = "io.github.lee.brick.kmp.buildlogic"
