export function nextDeliveryDays() {
  const today = new Date();
  return Array.from({length: 7}, (_, offset) => {
    const date = new Date(today.getFullYear(), today.getMonth(), today.getDate() + offset + 1);
    const key = [date.getFullYear(), date.getMonth() + 1, date.getDate()].map(value => String(value).padStart(2, "0")).join("-");
    return { key, day: date.toLocaleDateString(undefined,{weekday:"short"}), date: date.toLocaleDateString(undefined,{month:"short",day:"numeric"}), available:true };
  });
}
