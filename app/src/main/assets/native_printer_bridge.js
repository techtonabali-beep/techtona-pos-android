(function(window){
  'use strict';
  var N=window.TechtonaAndroid;
  var pending={},count=0;
  function config(){
    var name=N.getPrinterName();
    return {
      idUser:0, url:'android://bluetooth', token:'android-native',
      printer:name, receiptPrinter:name, barcodePrinter:'',
      autoPrint:N.isAutoPrint(), receiptCopies:N.getCopies(),
      paper:String(N.getPaperWidth())
    };
  }
  function printText(text,options) {
    options=options||{};
    return new Promise(function(resolve,reject){
      if (!N.getPrinterName()) return reject(new Error('Pilih printer Bluetooth pada Menu APK → Printer Bluetooth.'));
      var id='p'+Date.now()+'_'+(++count);
      var timer=setTimeout(function(){delete pending[id];reject(new Error('Printer tidak merespons. Periksa koneksi Bluetooth.'));},35000);
      pending[id]={resolve:resolve,reject:reject,timer:timer};
      try { N.printText(id,String(text||''),Number(options.copies||N.getCopies())); }
      catch(e){clearTimeout(timer);delete pending[id];reject(e);}
    });
  }
  window.__TechtonaBTResolved=function(id,success,message){
    var p=pending[id]; if(!p)return;
    clearTimeout(p.timer);delete pending[id];
    if(success)p.resolve({success:true,message:message});
    else p.reject(new Error(message||'Gagal mengirim nota'));
  };
  function fetchJson(url) {
    return fetch(url,{credentials:'same-origin',cache:'no-store',headers:{Accept:'application/json'}})
      .then(function(res){if(!res.ok)throw new Error('HTTP '+res.status);return res.json();})
      .then(function(json){if(!json || json.success===false)throw new Error((json&&json.message)||'Gagal memuat nota');return json.data;});
  }
  function sale(id){
    var base=window.APP_BASE_URL||'';
    return fetchJson(base+'/penjualan-apotik/print-receipt?id='+encodeURIComponent(id))
      .then(function(data){return printText(data.text,{copies:N.getCopies(),job_name:data.job_name});});
  }
  function unsupported(){
    return Promise.reject(new Error('Cetak label TSPL tidak didukung oleh printer nota Bluetooth ESC/POS. Gunakan printer label tersendiri.'));
  }
  function toastError(message){
    if(window.Swal)window.Swal.fire({toast:true,position:'top-end',icon:'warning',title:'Printer Bluetooth: '+message,showConfirmButton:false,timer:4500});
    else console.warn('Printer Bluetooth: '+message);
  }
  window.NativePOSPrinterBridge={
    getConfig:config,
    loadConfig:function(){return Promise.resolve(config());},
    setMemoryConfig:function(){return config();},
    status:function(){return Promise.resolve({online:!!N.getPrinterName(),version:'Techtona Android Bluetooth 1.1'});},
    printers:function(){return Promise.resolve({printers:N.getPrinterName()?[N.getPrinterName()]:[]});},
    printText:printText,
    printRaw:unsupported,
    printApotikSale:sale,
    autoPrintApotikSale:function(id){return N.isAutoPrint()?sale(id):Promise.resolve({skipped:true});},
    printBarcodeLabel:unsupported,
    toastError:toastError
  };
})(window);
