import React from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import type { BottomTabBarProps } from '@react-navigation/bottom-tabs';
import { OnjiTheme as t } from '@/constants/OnjiTheme';

type Props = BottomTabBarProps & { visibleRoutes: readonly string[] };

export default function WorkspaceTabs({state, descriptors, navigation, visibleRoutes}: Props) {
  const {bottom} = useSafeAreaInsets();
  return (
    <View style={[s.bar, {paddingBottom: Math.max(5,bottom)}]}>
      {visibleRoutes.map(name => {
        const route = state.routes.find(item => item.name === name);
        if (!route) return null;
        const { options } = descriptors[route.key];
        const active = state.routes[state.index]?.key === route.key;
        const label = options.title || route.name;
        const color = active ? t.forest : t.secondaryText;
        return (
          <Pressable key={route.key}
            accessibilityRole="tab"
            accessibilityState={{selected:active}}
            aria-selected={active}
            accessibilityLabel={options.tabBarAccessibilityLabel || label}
            testID={options.tabBarButtonTestID}
            onLongPress={() => navigation.emit({type:'tabLongPress',target:route.key})}
            onPress={() => {
              const e = navigation.emit({type:'tabPress',target:route.key,canPreventDefault:true});
              if (!active && !e.defaultPrevented) navigation.navigate(route.name,route.params);
            }}
            style={({pressed})=>[s.item, pressed && s.pressed]}>
            <View style={[s.icon,active && s.activeIcon]}>{options.tabBarIcon?.({color,focused:active,size:21})}</View>
            <Text numberOfLines={1} style={[s.label,{color,fontWeight:active?'800':'600'}]}>{label}</Text>
          </Pressable>
        );
      })}
    </View>
  );
}
const s = StyleSheet.create({
  bar: {flexDirection:'row',borderTopWidth:1,borderTopColor:t.line,backgroundColor:t.white,paddingTop:4,paddingHorizontal:4},
  item: {flex:1,minHeight:48,minWidth:0,justifyContent:'center',alignItems:'center',borderRadius:t.radius.action,gap:2},
  pressed: {backgroundColor:t.paper},
  icon: {alignItems:'center',justifyContent:'center',width:42,height:25,borderRadius:t.radius.pill},
  activeIcon: {backgroundColor:t.mint},
  label: {fontSize:11,lineHeight:15,maxWidth:'100%'},
});
