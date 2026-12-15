/********************************************************************************/
/*                                                                              */
/*              FeltSectionParser.java                                          */
/*                                                                              */
/*      Parse a markdown document into sections                                 */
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

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import edu.brown.cs.ivy.file.IvyLog;

class FeltSectionParser implements FeltConstants
{


/********************************************************************************/
/*                                                                              */
/*      Private Storage                                                         */
/*                                                                              */
/********************************************************************************/

private FeltManager     felt_manager;
private File            for_file;
private List<String>    content_lines;
private FeltElement     parse_root;
private FoamElementType elt_type;

private static final Pattern HEADING_PATTERN =
   Pattern.compile("^(#{1,6})\\s+(.*)$");




/********************************************************************************/
/*                                                                              */
/*      Constructors                                                            */
/*                                                                              */
/********************************************************************************/

FeltSectionParser(FeltManager fm,File f,FoamElementType typ,FeltElement root)
{
   felt_manager = fm;
   for_file = f;
   parse_root = root;
   elt_type = typ;
   
   try {
      content_lines = Files.readAllLines(for_file.toPath());
    }
   catch (IOException e) {
      IvyLog.logE("FELT","Problem reading outline file ",e);
      content_lines = null;
    } 
}

FeltSectionParser(String name,String cnts)
{
   for_file = new File(name);
   parse_root = null;
   content_lines = new ArrayList<>();
   if (cnts != null) {
      BufferedReader br = new BufferedReader(new StringReader(cnts));
      for ( ; ; ) {
         try {
            String ln = br.readLine();
            if (ln == null) break;
            content_lines.add(ln);
          }
         catch (IOException e) {
            IvyLog.logE("FELT","Problem reading string",e);
          }
       }
    }
   else {
      IvyLog.logE("FELT","Null contents provided to parser " + name);
    }
}


/********************************************************************************/
/*                                                                              */
/*      Access methods                                                          */
/*                                                                              */
/********************************************************************************/

void setParseRoot(FeltElement fe)
{
   parse_root = fe;
}

/********************************************************************************/
/*                                                                              */
/*      Parsing method                                                          */
/*                                                                              */
/********************************************************************************/

FeltElement parse()
{
   Deque<FeltElement> stack = new ArrayDeque<>();
   Map<FeltElement,Integer> levels = new HashMap<>();
   String enm = for_file.getName();
   int idx = enm.indexOf(".");
   if (idx > 0) enm = enm.substring(0,idx); 
   FeltElement root = parse_root;
   if (root == null) {
      root = new FeltElement(felt_manager.getProjectName(),enm,
            FoamElementType.DOCUMENT);
    }
   root.setFile(for_file);
   levels.put(root,0);
   stack.push(root);
   boolean incode = false;
   
   int lno = 0;
   for (String line : content_lines) {
      ++lno;
      if (line.trim().startsWith("```") || line.trim().startsWith("~~~")) {
         incode = !incode;
       }
      if (!incode) {
         Matcher matcher = HEADING_PATTERN.matcher(line);
         if (matcher.matches()) {
            int level = matcher.group(1).length();
            String title = matcher.group(2).trim();
            // Pop until we find a parent with a strictly lower heading level
            while (!stack.isEmpty() && levels.get(stack.peek()) >= level) {
               FeltElement pop = stack.pop();
               pop.setEndLine(lno);
             }
            FeltElement newnode = new FeltElement(title,
                  elt_type,stack.peek());
            levels.put(newnode,level);    
            newnode.setStartLine(lno);
            stack.push(newnode);
            continue;
          }
       }
      stack.peek().append(line);
    }
   ++lno;
   while (!stack.isEmpty()) {
      FeltElement n = stack.pop();
      n.setEndLine(lno);
    }
   
   return root;
}



}       // end of class FeltSectionParser




/* end of FeltSectionParser.java */

