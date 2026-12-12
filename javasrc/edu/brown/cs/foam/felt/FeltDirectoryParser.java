/********************************************************************************/
/*                                                                              */
/*              FeltDirectoryParser.java                                        */
/*                                                                              */
/*      Find internal instances from a directory                                */
/*                                                                              */
/********************************************************************************/
/*      Copyright 2025 Brown University -- Steven P. Reiss                    */
/*********************************************************************************
 *  Copyright 2025, Brown University, Providence, RI.                            *
 *                                                                               *
 *                        All Rights Reserved                                    *
 *                                                                               *
 * This program and the accompanying materials are made available under the      *
 * terms of the Eclipse Public License v1.0 which accompanies this distribution, *
 * and is available at                                                           *
 *      http://www.eclipse.org/legal/epl-v10.html                                *
 *                                                                               *
 ********************************************************************************/



package edu.brown.cs.foam.felt;

import java.io.File;
import java.util.HashSet;
import java.util.Set;

class FeltDirectoryParser implements FeltConstants
{


/********************************************************************************/
/*                                                                              */
/*      Private Storage                                                         */
/*                                                                              */
/********************************************************************************/

private File         base_file;
private FeltManager   felt_manager;

static final String [] UI_EXTENSIONS = { "md", "png", "jpg", "jpeg" };
static final String [] SCENARIO_EXTENSIONS = { "md", "txt" };


/********************************************************************************/
/*                                                                              */
/*      Constructors                                                            */
/*                                                                              */
/********************************************************************************/

FeltDirectoryParser(FeltManager fm,File base)
{
   felt_manager = fm;
   base_file = base;
}



/********************************************************************************/
/*                                                                              */
/*      Processing methods                                                      */
/*                                                                              */
/********************************************************************************/

FeltElement parse()
{
   FeltElement root = null;
   
   FoamDocumentType fdt = SPEC_FILES.get(base_file.getName());
   if (base_file.exists() && base_file.isDirectory() && fdt != null) {
      root = new FeltElement(felt_manager.getProjectName(),
            base_file.getName(),
            FoamElementType.DOCUMENT);
      root.setFile(base_file);
      for (File f : base_file.listFiles()) {
         if (f.getName().startsWith(".")) continue;
         if (felt_manager.ignoreFile(f)) continue;
         FeltElement fe = new FeltElement(f.getName(),
               FoamElementType.DATA_FILE,root);
         fe.setFile(f);
       }
    }
   
   return root;
}


FeltElement parseUI()
{
   FeltElement root = null;
   
   Set<String> exts = new HashSet<>();
   for (String s : UI_EXTENSIONS) {
      exts.add(s);
    }
   
   FoamDocumentType fdt = SPEC_FILES.get(base_file.getName());
   if (base_file.exists() && base_file.isDirectory() && fdt != null) {
      root = new FeltElement(felt_manager.getProjectName(),
            base_file.getName(),
            FoamElementType.DOCUMENT);
      root.setFile(base_file);
      Set<String> done = new HashSet<>();
      for (File f : base_file.listFiles()) {
         if (f.getName().startsWith(".")) continue;
         if (felt_manager.ignoreFile(f)) continue;
         String nm = f.getName();
         int idx = nm.lastIndexOf(".");
         if (idx < 0) continue;
         String ext = nm.substring(idx+1);
         nm = nm.substring(0,idx);
         if (!exts.contains(ext)) continue;
         if (!done.add(nm)) continue;
         FeltElement fe = new FeltElement(nm,
               FoamElementType.USER_INTERFACE,root);
         for (String s : exts) {
            String fnm = nm + "." + s;
            File f1 = new File(f.getParent(),fnm);
            if (f1.exists()) {
               FoamElementType fet = FoamElementType.UI_IMAGE;
               if (s.equals("md")) {
                  fet = FoamElementType.UI_DESCRIPTION;
                }
               FeltElement fe1 = new FeltElement(f.getName(),
                     fet,fe);
               fe1.setFile(f1);
             }
          }
       }
    }
   
   return root;
}




}       // end of class FeltDirectoryParser




/* end of FeltDirectoryParser.java */

