package com.example.easytravel.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 页面控制器，用于处理前端页面请求
 */
@Controller
public class PageController {

    /**
     * 处理根路径请求，返回index.html页面
     * @return index.html页面
     */
    @GetMapping("/")
    public String index() {
        return "index";
    }
    
    /**
     * 处理/about路径请求，返回about.html页面
     * @return about.html页面
     */
    @GetMapping("/about")
    public String about() {
        return "index";
    }
    
    /**
     * 处理/features路径请求，返回features.html页面
     * @return features.html页面
     */
    @GetMapping("/features")
    public String features() {
        return "index";
    }
    
    /**
     * 处理/destinations路径请求，返回destinations.html页面
     * @return destinations.html页面
     */
    @GetMapping("/destinations")
    public String destinations() {
        return "index";
    }
    
    /**
     * 处理/travel-agent路径请求，返回travel-agent.html页面
     * @return travel-agent.html页面
     */
    @GetMapping("/travel-agent")
    public String travelAgent() {
        return "travel-agent";
    }
}