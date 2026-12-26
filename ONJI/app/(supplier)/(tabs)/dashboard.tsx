import { Ionicons } from '@expo/vector-icons';
import { router, useFocusEffect } from 'expo-router';
import React, { useState, useCallback } from 'react';
import { View, Text, Pressable, ScrollView, StyleSheet } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { secureStorage } from '@/lib/secureStorage';
import axiosInstance from '@/lib/api/axiosConfig';
import WorkspaceLaunchpad from '@/components/ui/WorkspaceLaunchpad';
import { OnjiTheme as t } from '@/constants/OnjiTheme';

export default function Dashboard() {
  const [notificationCount, setNotificationCount] = useState(0);
  useFocusEffect(
    useCallback(() => {
      const fetchRequests = async () => {
        try {
          const supplierId = await secureStorage.getItem("userId");
          if (!supplierId) return;

          const response = await axiosInstance.get(
            `/api/connections/supplier/${supplierId}/requests`
          );
          
          setNotificationCount(response.data ? response.data.length : 0);
        } catch (error) {
          console.error("Error fetching notification status:", error);
        }
      };

      fetchRequests();
    }, [])
  );


  return <SafeAreaView edges={['top','left','right']} style={s.page}>
    <View style={s.header}>
      <View style={s.headerCopy}>
        <Text style={s.eyebrow}>ONJIMART</Text>
        <Text accessibilityRole="header" style={s.heading}>Overview</Text>
      </View>
      <Pressable style={s.icon} accessibilityRole="button" accessibilityLabel={notificationCount ? `Notifications, ${notificationCount} pending` : 'Notifications'} onPress={()=>router.push('/(supplier)/notifications')}>
        <Ionicons name="notifications-outline" size={21} color={t.forest}/>
        {notificationCount>0&&<View style={s.badge}><Text style={s.badgeText}>{notificationCount>99?'99+':notificationCount}</Text></View>}
      </Pressable>
      <Pressable style={s.icon} accessibilityRole="button" accessibilityLabel="Profile" onPress={()=>router.push('/(supplier)/profile')}><Ionicons name="person-outline" size={21} color={t.forest}/></Pressable>
    </View>
    <ScrollView contentContainerStyle={s.scroll}>
      <WorkspaceLaunchpad role="supplier"
        primary={{title:'Open orders',detail:'Review requests and manage deliveries.',icon:'list-outline',onPress:()=>router.push('/(supplier)/(tabs)/cart')}}
        actions={[
          {title:'Catalog',detail:'Manage products and availability.',icon:'cube-outline',onPress:()=>router.push('/(supplier)/(tabs)/store')},
          {title:'Partners',detail:'View retailer connections and requests.',icon:'people-outline',onPress:()=>router.push('/(supplier)/(tabs)/Vendor')},
          {title:'Invoices & credit',detail:'Find invoices and act on credit requests.',icon:'receipt-outline',onPress:()=>router.push('/(supplier)/(tabs)/invoice')},
        ]}/>
    </ScrollView>
  </SafeAreaView>
}
const s=StyleSheet.create({
  page:{flex:1,backgroundColor:t.paper},
  header:{flexDirection:'row',paddingHorizontal:16,paddingVertical:10,gap:8,alignItems:'center',backgroundColor:t.white,borderBottomWidth:1,borderBottomColor:t.line},
  headerCopy:{flex:1,minWidth:0},
  eyebrow:{fontSize:10,fontWeight:'800',letterSpacing:1.2,color:t.secondaryText},
  heading:{fontSize:22,fontWeight:'800',color:t.ink},
  icon:{width:44,height:44,borderRadius:12,backgroundColor:t.mint,alignItems:'center',justifyContent:'center'},
  badge:{position:'absolute',right:-3,top:-3,minWidth:18,borderRadius:9,paddingHorizontal:3,backgroundColor:t.forest,alignItems:'center'},
  badgeText:{color:t.white,fontSize:10,lineHeight:17,fontWeight:'800'},
  scroll:{paddingBottom:27},
});
