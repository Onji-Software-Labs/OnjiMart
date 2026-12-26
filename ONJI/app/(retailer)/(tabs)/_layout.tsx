import React from 'react';
import { Tabs } from 'expo-router';
import WorkspaceTabs from '@/components/ui/WorkspaceTabs';
import { Feather, MaterialIcons, FontAwesome5 } from '@expo/vector-icons';

export default function RetailerTabs() {
  return (
    <Tabs
      initialRouteName="home"
      screenOptions={{ 
        headerShown: false,
        tabBarHideOnKeyboard: true,
      }}
      tabBar={(props) => <WorkspaceTabs {...props} visibleRoutes={['home', 'supplier', 'cart', 'invoice']} />}
    >
      <Tabs.Screen
        name="home"
        options={{
          title: 'Shop',
          tabBarIcon: ({ color }) => <Feather name="home" size={24} color={color} />,
        }}
      />
      <Tabs.Screen
        name="supplier"
        options={{
          title: 'Suppliers',
          tabBarIcon: ({ color }) => <MaterialIcons name="person-pin" size={24} color={color} />,
        }}
      />
      <Tabs.Screen
        name="cart"
        options={{
          title: 'Cart',
          tabBarIcon: ({ color }) => <Feather name="shopping-cart" size={24} color={color} />,
        }}
      />
      <Tabs.Screen
        name="invoice"
        options={{
          title: 'Invoices',
          tabBarIcon: ({ color }) => <FontAwesome5 name="file-invoice" size={22} color={color} />,
        }}
      />
      <Tabs.Screen name="invoiceDetails" options={{ href: null }} />
    </Tabs>
  );
}
